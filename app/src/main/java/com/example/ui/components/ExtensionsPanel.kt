package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.terminal.MultiLanguageRunner
import com.example.data.terminal.RunnerRuntimeSpec
import com.example.data.terminal.TermuxAptRepo
import com.example.data.terminal.TermuxCatalogTab
import com.example.data.terminal.TermuxExtensionPkg
import com.example.data.terminal.TermuxRepoCatalogService
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.viewmodel.MissingRuntimePrompt
import com.example.util.DevicePerformanceProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Live Termux APT Package Manager panel inside the RonIDE workspace drawer.
 * Automatically fetches official Termux repository packages (`Packages.gz`) and organizes them into
 * three tabs: Languages, Extensions, and Libs, with direct `pkg` / `apt` install & remove actions.
 */
@Composable
fun ExtensionsPanel(
    packages: List<TermuxExtensionPkg>,
    installedIds: Set<String>,
    installingIds: Set<String>,
    isLoadingRepo: Boolean,
    repoSourceLabel: String,
    repoErrorMessage: String?,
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
    val pageStep = remember { DevicePerformanceProfile.extensionsPageSize }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(TermuxCatalogTab.LANGUAGES) }
    var selectedRepo by remember { mutableStateOf<TermuxAptRepo?>(null) } // null = All repos
    var installedOnly by remember { mutableStateOf(false) }
    var customPkgInput by remember { mutableStateOf("") }
    var visibleLimit by remember { mutableIntStateOf(pageStep) }

    LaunchedEffect(selectedTab, selectedRepo, searchQuery, installedOnly) {
        visibleLimit = pageStep
    }

    // Pre-partition packages by tab once per catalog refresh so tab switching is instant O(1)
    val packagesByTab = remember(packages) {
        packages.groupBy { it.tab }
    }

    // Single O(N) pass to count packages per tab (respecting selected repo) and per repo
    val counts = remember(packages, selectedRepo) {
        var langs = 0
        var exts = 0
        var libs = 0
        var mainCnt = 0
        var x11Cnt = 0
        var turCnt = 0
        for (pkg in packages) {
            when (pkg.repo) {
                TermuxAptRepo.MAIN -> mainCnt++
                TermuxAptRepo.X11 -> x11Cnt++
                TermuxAptRepo.TUR -> turCnt++
            }
            if (selectedRepo == null || pkg.repo == selectedRepo) {
                when (pkg.tab) {
                    TermuxCatalogTab.LANGUAGES -> langs++
                    TermuxCatalogTab.EXTENSIONS -> exts++
                    TermuxCatalogTab.LIBS -> libs++
                }
            }
        }
        intArrayOf(langs, exts, libs, mainCnt, x11Cnt, turCnt)
    }

    // Off-main-thread debounced filtering so searching 4,000+ APT packages never drops frames on low-end devices
    var filtered by remember { mutableStateOf<List<TermuxExtensionPkg>>(emptyList()) }
    LaunchedEffect(packagesByTab, selectedTab, selectedRepo, installedOnly, searchQuery, installedIds) {
        val query = searchQuery.trim()
        if (query.isNotEmpty()) {
            delay(140)
        }
        val bucket = packagesByTab[selectedTab].orEmpty()
        filtered = withContext(Dispatchers.Default) {
            if (selectedRepo == null && !installedOnly && query.isEmpty()) {
                bucket
            } else {
                val out = ArrayList<TermuxExtensionPkg>(bucket.size.coerceAtMost(256))
                for (pkg in bucket) {
                    if (selectedRepo != null && pkg.repo != selectedRepo) continue
                    if (installedOnly && pkg.id !in installedIds) continue
                    if (query.isNotEmpty() &&
                        !pkg.displayName.contains(query, ignoreCase = true) &&
                        !pkg.pkgName.contains(query, ignoreCase = true) &&
                        !pkg.description.contains(query, ignoreCase = true)
                    ) {
                        continue
                    }
                    out.add(pkg)
                }
                out
            }
        }
    }

    val displayed = remember(filtered, visibleLimit) {
        if (filtered.size <= visibleLimit) filtered else filtered.subList(0, visibleLimit)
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
                    text = "TERMUX PACKAGES",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${packages.size} pkgs • ${installedIds.size} installed",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = repoSourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.gutterText,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onRunPkgUpdate,
                modifier = Modifier.size(34.dp).testTag("ext_pkg_update_btn")
            ) {
                Icon(
                    Icons.Rounded.SystemUpdateAlt,
                    contentDescription = "Run pkg update",
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onRefreshInstalled,
                modifier = Modifier.size(34.dp).testTag("ext_refresh_btn")
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Sync Termux APT package list",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (isLoadingRepo) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = palette.accent,
                trackColor = palette.borderSubtle
            )
        }

        Spacer(Modifier.height(6.dp))

        // 3-Tab Segmented Bar: Languages | Extensions | Libs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.gutterBg)
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            CatalogSegmentTab(
                tab = TermuxCatalogTab.LANGUAGES,
                icon = Icons.Rounded.Code,
                count = counts[0],
                selected = selectedTab == TermuxCatalogTab.LANGUAGES,
                onClick = { selectedTab = TermuxCatalogTab.LANGUAGES },
                modifier = Modifier.weight(1f)
            )
            CatalogSegmentTab(
                tab = TermuxCatalogTab.EXTENSIONS,
                icon = Icons.Rounded.Extension,
                count = counts[1],
                selected = selectedTab == TermuxCatalogTab.EXTENSIONS,
                onClick = { selectedTab = TermuxCatalogTab.EXTENSIONS },
                modifier = Modifier.weight(1f)
            )
            CatalogSegmentTab(
                tab = TermuxCatalogTab.LIBS,
                icon = Icons.Rounded.Memory,
                count = counts[2],
                selected = selectedTab == TermuxCatalogTab.LIBS,
                onClick = { selectedTab = TermuxCatalogTab.LIBS },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(6.dp))

        // Repo Filter Strip: All | Main | X11 | TUR (pre-installed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            RepoFilterChip(
                label = "All",
                selected = selectedRepo == null,
                accentColor = palette.accent,
                tag = "ext_repo_all",
                onClick = { selectedRepo = null },
                modifier = Modifier.weight(1f)
            )
            RepoFilterChip(
                label = "Main",
                selected = selectedRepo == TermuxAptRepo.MAIN,
                accentColor = palette.accent,
                tag = "ext_repo_main",
                onClick = { selectedRepo = if (selectedRepo == TermuxAptRepo.MAIN) null else TermuxAptRepo.MAIN },
                modifier = Modifier.weight(1f)
            )
            RepoFilterChip(
                label = "X11 (${counts[4]})",
                selected = selectedRepo == TermuxAptRepo.X11,
                accentColor = Color(0xFF38BDF8),
                tag = "ext_repo_x11",
                onClick = { selectedRepo = if (selectedRepo == TermuxAptRepo.X11) null else TermuxAptRepo.X11 },
                modifier = Modifier.weight(1.25f)
            )
            RepoFilterChip(
                label = "TUR (${counts[5]})",
                selected = selectedRepo == TermuxAptRepo.TUR,
                accentColor = Color(0xFFF59E0B),
                tag = "ext_repo_tur",
                onClick = { selectedRepo = if (selectedRepo == TermuxAptRepo.TUR) null else TermuxAptRepo.TUR },
                modifier = Modifier.weight(1.25f)
            )
        }

        Spacer(Modifier.height(7.dp))

        // Search Box + Installed Filter Toggle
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
                placeholder = when (selectedTab) {
                    TermuxCatalogTab.LANGUAGES -> "Search python, rust, go, clang..."
                    TermuxCatalogTab.EXTENSIONS -> "Search git, neovim, tmux, ffmpeg..."
                    TermuxCatalogTab.LIBS -> "Search openssl, libcurl, python-..."
                },
                modifier = Modifier.weight(1f).testTag("ext_search_input")
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (installedOnly) palette.runGreen.copy(alpha = 0.22f) else palette.surfaceElevated)
                    .border(
                        1.dp,
                        if (installedOnly) palette.runGreen else palette.borderSubtle,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { installedOnly = !installedOnly }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("ext_filter_installed")
            ) {
                Text(
                    text = "Inst",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (installedOnly) palette.runGreen else palette.gutterText,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(7.dp))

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

        Spacer(Modifier.height(7.dp))
        HorizontalDivider(color = palette.borderSubtle)

        // Package Catalog List
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            contentPadding = PaddingValues(10.dp)
        ) {
            if (!repoErrorMessage.isNullOrBlank()) {
                item(key = "repo_error_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onRefreshInstalled)
                            .padding(9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Repo sync offline ($repoErrorMessage). Tap to retry.",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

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

            if (displayed.isEmpty()) {
                item(key = "empty_state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = when (selectedTab) {
                                TermuxCatalogTab.LANGUAGES -> Icons.Rounded.Code
                                TermuxCatalogTab.EXTENSIONS -> Icons.Rounded.Extension
                                TermuxCatalogTab.LIBS -> Icons.Rounded.Memory
                            },
                            contentDescription = null,
                            tint = palette.gutterText,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (isLoadingRepo) {
                                "Fetching live Termux APT packages..."
                            } else if (installedOnly) {
                                "No installed ${selectedTab.label.lowercase()} yet"
                            } else {
                                "No matching packages in ${selectedTab.label}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.gutterText
                        )
                    }
                }
            } else {
                items(displayed, key = { it.id }) { pkg ->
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

                if (filtered.size > displayed.size) {
                    val remaining = filtered.size - displayed.size
                    item(key = "load_more_packages") {
                        OutlinedButton(
                            onClick = { visibleLimit += pageStep },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ext_load_more_btn")
                        ) {
                            Text(
                                text = "Load more (+${remaining.coerceAtMost(pageStep)} of $remaining remaining)",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSegmentTab(
    tab: TermuxCatalogTab,
    icon: ImageVector,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.22f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag("ext_tab_${tab.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = if (selected) palette.accent else palette.gutterText,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = tab.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) palette.accent else palette.textPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = count.toString(),
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = if (selected) palette.accent else palette.gutterText
        )
    }
}

@Composable
private fun RepoFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) accentColor.copy(alpha = 0.2f) else palette.surfaceElevated)
            .border(
                1.dp,
                if (selected) accentColor else palette.borderSubtle,
                RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = if (selected) accentColor else palette.gutterText,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
    val sizeText = remember(pkg.installedSizeKb) {
        TermuxRepoCatalogService.formatSizeKb(pkg.installedSizeKb)
    }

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
                imageVector = when {
                    isInstalled -> Icons.Rounded.CheckCircle
                    pkg.tab == TermuxCatalogTab.LANGUAGES -> Icons.Rounded.Code
                    pkg.tab == TermuxCatalogTab.LIBS -> Icons.Rounded.Memory
                    else -> Icons.Rounded.Extension
                },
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = pkg.pkgName,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = palette.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (pkg.version.isNotBlank()) {
                        Text(
                            text = pkg.version.substringBefore('-'),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = palette.gutterText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (sizeText.isNotEmpty()) {
                        Text(
                            text = sizeText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = palette.gutterText,
                            maxLines = 1
                        )
                    }
                }
            }
            val repoBadgeColor = when (pkg.repo) {
                TermuxAptRepo.X11 -> Color(0xFF38BDF8)
                TermuxAptRepo.TUR -> Color(0xFFF59E0B)
                TermuxAptRepo.MAIN -> palette.gutterText
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when {
                            isInstalling -> palette.accent.copy(alpha = 0.2f)
                            isInstalled -> palette.runGreen.copy(alpha = 0.18f)
                            pkg.repo != TermuxAptRepo.MAIN -> repoBadgeColor.copy(alpha = 0.16f)
                            else -> palette.gutterBg
                        }
                    )
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = when {
                        isInstalling -> "Installing"
                        isInstalled -> "Installed"
                        else -> pkg.repo.shortBadge
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isInstalling -> palette.accent
                        isInstalled -> palette.runGreen
                        else -> repoBadgeColor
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
