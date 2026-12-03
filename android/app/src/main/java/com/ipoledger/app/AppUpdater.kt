package com.ipoledger.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.URL
import kotlin.math.max

data class AppReleaseInfo(
    val version: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    val minimumAndroid: String
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class UpdateAvailable(val currentVersion: String, val release: AppReleaseInfo) : UpdateCheckState
    data class Failed(val message: String) : UpdateCheckState
}

fun isNewerVersion(current: String, candidate: String): Boolean {
    fun parseParts(raw: String): List<Int>? {
        val core = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        if (core.isBlank()) return null
        val segments = core.split('.')
        val numbers = segments.map { it.toIntOrNull() ?: return null }
        return if (numbers.isEmpty()) null else numbers
    }
    val cur = parseParts(current) ?: return false
    val cand = parseParts(candidate) ?: return false
    val count = max(cur.size, cand.size)
    for (i in 0 until count) {
        val a = cur.getOrElse(i) { 0 }
        val b = cand.getOrElse(i) { 0 }
        if (b > a) return true
        if (b < a) return false
    }
    return false
}

fun websiteUpdateUrl(baseUrl: String, fallbackUrl: String): String {
    val trimmed = baseUrl.trim().trimEnd('/')
    if (trimmed.isBlank()) return fallbackUrl
    val parsed = runCatching { URL(trimmed) }.getOrNull() ?: return fallbackUrl
    if (parsed.protocol !in listOf("http", "https") || parsed.host.isNullOrBlank()) return fallbackUrl
    return "$trimmed/?download=android"
}

fun releaseDownloadUrl(baseUrl: String, path: String): String {
    if (path.startsWith("https://github.com/aaditya-arya/M_management/releases/download/")) return path
    require(Regex("/downloads/Ledger-[0-9]+\\.[0-9]+\\.[0-9]+-testing\\.apk").matches(path)) {
        "The release download link could not be verified."
    }
    val origin = URL(baseUrl)
    require(origin.protocol == "https" && origin.host.isNotBlank() && origin.userInfo == null) {
        "An HTTPS workspace is required for app downloads."
    }
    return URL(origin, path).toExternalForm()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUpdateSheet(
    state: UpdateCheckState,
    currentVersion: String,
    baseUrl: String,
    onCheck: () -> Unit,
    onDownload: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(AuroraBlue, AuroraViolet, AuroraPink))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("Ledger updates", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Installed version v$currentVersion",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedContent(
                targetState = state,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "update state"
            ) { currentState ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (currentState) {
                        is UpdateCheckState.Idle, is UpdateCheckState.Checking -> {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                        color = AuroraViolet
                                    )
                                    Column {
                                        Text(
                                            "Checking for updates…",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        )
                                        Text(
                                            "Contacting your Ledger website release feed.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        is UpdateCheckState.UpToDate -> {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column {
                                        Text(
                                            "Ledger is up to date",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            "You are running the latest build (v${currentState.currentVersion}).",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = onCheck,
                                shape = RoundedCornerShape(28.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Check again")
                            }
                        }

                        is UpdateCheckState.UpdateAvailable -> {
                            val sizeMb = ((currentState.release.sizeBytes + 1048575L) / 1048576L).coerceAtLeast(1L)
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    StatusPill("Update available", StatusTone.Aurora)
                                    Text(
                                        "v${currentState.currentVersion} → v${currentState.release.version}",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Text(
                                        "~$sizeMb MB · Android ${currentState.release.minimumAndroid}+",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Opens your Ledger website to download and install the update in place without losing your workspace.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            LiquidButton(
                                onClick = { onDownload(websiteUpdateUrl(baseUrl, currentState.release.url)) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            ) {
                                Text("Download update")
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Rounded.ArrowOutward, null, Modifier.size(18.dp))
                            }
                        }

                        is UpdateCheckState.Failed -> {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        currentState.message,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LiquidButton(
                                    onClick = onCheck,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Try again")
                                }
                                if (baseUrl.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { onDownload(websiteUpdateUrl(baseUrl, baseUrl)) },
                                        shape = RoundedCornerShape(28.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text("Open website")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
