package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.terminal.AptDownloadSnapshot
import com.example.data.terminal.IdeFirstTimeSetupRunner
import com.example.ui.theme.LocalSyntaxPalette
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

private enum class SetupStepStatus {
    PENDING,
    RUNNING,
    DONE,
    WARNING,
    ERROR
}

@Immutable
private data class SetupUiState(
    val bootstrapStatus: SetupStepStatus = SetupStepStatus.PENDING,
    val bootstrapPercent: Int = 0,
    val bootstrapDetail: String = "Waiting to install Linux environment...",
    val aptStatus: SetupStepStatus = SetupStepStatus.PENDING,
    val aptSnapshot: AptDownloadSnapshot = AptDownloadSnapshot(),
    val aptError: String? = null,
    val storageStatus: SetupStepStatus = SetupStepStatus.PENDING,
    val storageDetail: String = "Waiting to configure workspace storage...",
    val fatalError: String? = null,
    val allFinished: Boolean = false
)

/**
 * Full-screen first-launch setup UI shown once before opening the IDE workspace.
 * Installs the Linux bootstrap, runs `apt update && apt upgrade -y && apt install -y tur-repo`
 * with live download progress, and configures workspace storage symlinks (`~/storage`).
 */
@Composable
fun FirstTimeSetupScreen(
    onSetupComplete: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val syntax = LocalSyntaxPalette.current

    var uiState by remember { mutableStateOf(SetupUiState()) }
    var runAttempt by remember { mutableIntStateOf(0) }
    var skipAptOnNextRun by remember { mutableStateOf(false) }

    val pendingPermissionResult = remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        pendingPermissionResult.value?.complete(granted)
        pendingPermissionResult.value = null
    }

    LaunchedEffect(runAttempt, skipAptOnNextRun) {
        val skipApt = skipAptOnNextRun
        var aptSucceeded = false

        // Step 1: Install Linux environment (bootstrap)
        if (uiState.bootstrapStatus != SetupStepStatus.DONE) {
            uiState = uiState.copy(
                bootstrapStatus = SetupStepStatus.RUNNING,
                bootstrapPercent = 2,
                bootstrapDetail = "Preparing Linux environment...",
                fatalError = null
            )
            val bootstrapErr = IdeFirstTimeSetupRunner.runBootstrapStep(context) { pct, detail ->
                uiState = uiState.copy(
                    bootstrapPercent = pct.coerceIn(0, 100),
                    bootstrapDetail = detail
                )
            }
            if (bootstrapErr != null) {
                uiState = uiState.copy(
                    bootstrapStatus = SetupStepStatus.ERROR,
                    bootstrapDetail = bootstrapErr,
                    fatalError = bootstrapErr
                )
                return@LaunchedEffect
            }
            uiState = uiState.copy(
                bootstrapStatus = SetupStepStatus.DONE,
                bootstrapPercent = 100,
                bootstrapDetail = "Linux environment installed"
            )
        }

        // Step 2: Run apt update && apt upgrade -y && apt install -y tur-repo && apt update
        if (skipApt) {
            uiState = uiState.copy(
                aptStatus = SetupStepStatus.WARNING,
                aptError = null,
                aptSnapshot = uiState.aptSnapshot.copy(
                    phaseLabel = "Skipped offline — you can run apt update later",
                    currentActionText = "Offline mode selected"
                )
            )
        } else if (uiState.aptStatus != SetupStepStatus.DONE) {
            uiState = uiState.copy(
                aptStatus = SetupStepStatus.RUNNING,
                aptError = null,
                aptSnapshot = AptDownloadSnapshot(
                    phaseIndex = 1,
                    phaseTotal = 4,
                    phaseLabel = "Updating package index...",
                    progressFraction = 0.04f,
                    currentActionText = "Connecting to package mirrors..."
                )
            )
            val aptResult = IdeFirstTimeSetupRunner.runAptUpgradeStep(context) { snapshot ->
                uiState = uiState.copy(aptSnapshot = snapshot)
            }
            if (!aptResult.success) {
                uiState = uiState.copy(
                    aptStatus = SetupStepStatus.ERROR,
                    aptSnapshot = aptResult.lastSnapshot,
                    aptError = aptResult.errorMessage ?: "Package update failed."
                )
                return@LaunchedEffect
            }
            aptSucceeded = true
            uiState = uiState.copy(
                aptStatus = SetupStepStatus.DONE,
                aptSnapshot = aptResult.lastSnapshot.copy(progressFraction = 1f),
                aptError = null
            )
        } else {
            aptSucceeded = true
        }

        // Step 3: Storage setup (request storage permission + create ~/storage symlinks)
        uiState = uiState.copy(
            storageStatus = SetupStepStatus.RUNNING,
            storageDetail = "Requesting storage access..."
        )
        val hasStoragePermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED

        val granted = if (hasStoragePermission) {
            true
        } else {
            val deferred = CompletableDeferred<Boolean>()
            pendingPermissionResult.value = deferred
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            deferred.await()
        }

        if (granted) {
            uiState = uiState.copy(storageDetail = "Creating workspace storage links...")
            val storageErr = IdeFirstTimeSetupRunner.runStorageSetupStep(context)
            if (storageErr == null) {
                uiState = uiState.copy(
                    storageStatus = SetupStepStatus.DONE,
                    storageDetail = "Storage linked to ~/storage"
                )
            } else {
                uiState = uiState.copy(
                    storageStatus = SetupStepStatus.WARNING,
                    storageDetail = "Storage setup completed with limited access"
                )
            }
        } else {
            // Still create ~/storage directory safely or leave private workspace ready
            uiState = uiState.copy(
                storageStatus = SetupStepStatus.WARNING,
                storageDetail = "Storage permission skipped — using private workspace"
            )
        }

        IdeFirstTimeSetupRunner.markSetupCompleted(
            context = context,
            aptUpgraded = aptSucceeded
        )
        uiState = uiState.copy(allFinished = true)
        delay(450L)
        onSetupComplete()
    }

    val overallProgress = remember(uiState) {
        val step1 = when (uiState.bootstrapStatus) {
            SetupStepStatus.DONE -> 1f
            SetupStepStatus.RUNNING -> uiState.bootstrapPercent / 100f
            else -> 0f
        }
        val step2 = when (uiState.aptStatus) {
            SetupStepStatus.DONE, SetupStepStatus.WARNING -> 1f
            SetupStepStatus.RUNNING -> uiState.aptSnapshot.progressFraction
            else -> 0f
        }
        val step3 = when (uiState.storageStatus) {
            SetupStepStatus.DONE, SetupStepStatus.WARNING -> 1f
            SetupStepStatus.RUNNING -> 0.5f
            else -> 0f
        }
        (step1 * 0.25f + step2 * 0.65f + step3 * 0.10f).coerceIn(0f, 1f)
    }

    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("first_time_setup_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Brand & Heading
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.primaryContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = "RonIDE setup icon",
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (uiState.allFinished) "Your IDE is ready" else "Setting up your IDE",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Preparing Linux tools, package repositories, and workspace storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            // Overall progress bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            uiState.allFinished -> "Opening RonIDE..."
                            uiState.fatalError != null -> "Environment setup paused"
                            uiState.aptError != null -> "Package download paused"
                            else -> "First-time setup progress"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        text = "${(overallProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { overallProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (uiState.fatalError != null || uiState.aptError != null) {
                        colors.error
                    } else {
                        colors.primary
                    },
                    trackColor = colors.surfaceVariant,
                    strokeCap = StrokeCap.Butt
                )
            }

            // Step 1: Bootstrap
            SetupStepCard(
                icon = Icons.Rounded.Memory,
                title = "1. Install Linux Environment",
                subtitle = uiState.bootstrapDetail,
                status = uiState.bootstrapStatus,
                progressFraction = if (uiState.bootstrapStatus == SetupStepStatus.RUNNING) {
                    uiState.bootstrapPercent / 100f
                } else null,
                badgeText = if (uiState.bootstrapStatus == SetupStepStatus.RUNNING) {
                    "${uiState.bootstrapPercent}%"
                } else null
            )

            // Step 2: APT Update, Upgrade & TUR Repo (with live download process)
            val aptSnap = uiState.aptSnapshot
            val aptBadge = when (uiState.aptStatus) {
                SetupStepStatus.RUNNING -> "${(aptSnap.progressFraction * 100).toInt()}%"
                SetupStepStatus.DONE -> "Done"
                SetupStepStatus.WARNING -> "Skipped"
                SetupStepStatus.ERROR -> "Failed"
                SetupStepStatus.PENDING -> null
            }
            val aptSubtitle = when (uiState.aptStatus) {
                SetupStepStatus.PENDING -> "Runs apt update, apt upgrade, and configures repositories"
                SetupStepStatus.RUNNING -> aptSnap.currentActionText
                SetupStepStatus.DONE -> aptSnap.fetchedSummaryText.ifBlank { "All packages and repositories updated" }
                SetupStepStatus.WARNING -> aptSnap.phaseLabel
                SetupStepStatus.ERROR -> uiState.aptError ?: "Package update failed"
            }

            SetupStepCard(
                icon = Icons.Rounded.Download,
                title = "2. Update & Upgrade Packages",
                subtitle = aptSubtitle,
                status = uiState.aptStatus,
                progressFraction = if (uiState.aptStatus == SetupStepStatus.RUNNING) {
                    aptSnap.progressFraction
                } else null,
                badgeText = aptBadge
            ) {
                if (uiState.aptStatus == SetupStepStatus.RUNNING ||
                    uiState.aptStatus == SetupStepStatus.ERROR ||
                    aptSnap.recentLogLines.isNotEmpty()
                ) {
                    Spacer(modifier = Modifier.height(10.dp))

                    // Live download metrics row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Phase ${aptSnap.phaseIndex}/${aptSnap.phaseTotal}: ${aptSnap.phaseLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val metricsText = buildString {
                            if (aptSnap.downloadedCount > 0) {
                                append("${aptSnap.downloadedCount} fetched")
                            }
                            if (aptSnap.totalDownloadSizeText.isNotEmpty()) {
                                if (isNotEmpty()) append(" · ")
                                append(aptSnap.totalDownloadSizeText)
                            }
                        }
                        if (metricsText.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = metricsText,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Compact live APT download log console
                    AptLiveConsole(
                        lines = aptSnap.recentLogLines,
                        backgroundColor = syntax.editorBg,
                        textColor = syntax.textPrimary,
                        accentColor = colors.primary
                    )
                }
            }

            // Step 3: Storage Setup
            SetupStepCard(
                icon = Icons.Rounded.FolderOpen,
                title = "3. Setup Workspace Storage",
                subtitle = uiState.storageDetail,
                status = uiState.storageStatus,
                progressFraction = null,
                badgeText = when (uiState.storageStatus) {
                    SetupStepStatus.DONE -> "Linked"
                    SetupStepStatus.WARNING -> "Local"
                    else -> null
                }
            )

            // Recovery / Error Controls
            if (uiState.fatalError != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        uiState = SetupUiState()
                        skipAptOnNextRun = false
                        runAttempt++
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("setup_retry_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Retry setup",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Retry Setup")
                }
            } else if (uiState.aptError != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            skipAptOnNextRun = true
                            runAttempt++
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("setup_skip_apt_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Continue Offline")
                    }
                    Button(
                        onClick = {
                            skipAptOnNextRun = false
                            runAttempt++
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("setup_retry_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Retry package update",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry Update")
                    }
                }
            } else {
                Text(
                    text = if (uiState.allFinished) {
                        "Everything is configured. Launching workspace..."
                    } else {
                        "This setup runs once on first launch. Your IDE will open automatically."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun SetupStepCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    status: SetupStepStatus,
    progressFraction: Float?,
    badgeText: String?,
    extraContent: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val borderColor = when (status) {
        SetupStepStatus.RUNNING -> colors.primary
        SetupStepStatus.ERROR -> colors.error
        SetupStepStatus.DONE -> colors.outlineVariant
        SetupStepStatus.WARNING -> colors.outlineVariant
        SetupStepStatus.PENDING -> colors.outlineVariant.copy(alpha = 0.6f)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StepStatusBadge(icon = icon, status = status)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!badgeText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = when (status) {
                                    SetupStepStatus.ERROR -> colors.error
                                    SetupStepStatus.RUNNING -> colors.primary
                                    else -> colors.onSurfaceVariant
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status == SetupStepStatus.ERROR) colors.error else colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (progressFraction != null) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = colors.primary,
                    trackColor = colors.surfaceVariant,
                    strokeCap = StrokeCap.Butt
                )
            }

            if (extraContent != null) {
                extraContent()
            }
        }
    }
}

@Composable
private fun StepStatusBadge(
    icon: ImageVector,
    status: SetupStepStatus
) {
    val colors = MaterialTheme.colorScheme
    val (bgColor, tintColor, displayIcon, desc) = when (status) {
        SetupStepStatus.DONE -> Quadruple(
            colors.primaryContainer,
            colors.primary,
            Icons.Rounded.CheckCircle,
            "Completed"
        )
        SetupStepStatus.RUNNING -> Quadruple(
            colors.primaryContainer,
            colors.onPrimaryContainer,
            icon,
            "In progress"
        )
        SetupStepStatus.ERROR -> Quadruple(
            colors.errorContainer,
            colors.error,
            Icons.Rounded.ErrorOutline,
            "Error"
        )
        SetupStepStatus.WARNING -> Quadruple(
            colors.secondaryContainer,
            colors.onSecondaryContainer,
            Icons.Rounded.CheckCircle,
            "Completed with note"
        )
        SetupStepStatus.PENDING -> Quadruple(
            colors.surfaceVariant,
            colors.onSurfaceVariant,
            Icons.Rounded.RadioButtonUnchecked,
            "Pending"
        )
    }

    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = displayIcon,
            contentDescription = desc,
            tint = tintColor,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun AptLiveConsole(
    lines: List<String>,
    backgroundColor: Color,
    textColor: Color,
    accentColor: Color
) {
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            listState.scrollToItem(lines.lastIndex)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp, max = 190.dp),
        shape = RoundedCornerShape(8.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        if (lines.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Starting package manager...",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    ),
                    color = textColor.copy(alpha = 0.65f)
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(lines, key = { index, _ -> index }) { _, line ->
                    val lineColor = when {
                        line.startsWith("==>") -> accentColor
                        line.startsWith("E:") || line.startsWith("Err:") -> MaterialTheme.colorScheme.error
                        line.startsWith("Get:") || line.startsWith("Fetched") -> accentColor.copy(alpha = 0.9f)
                        else -> textColor.copy(alpha = 0.85f)
                    }
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        ),
                        color = lineColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
