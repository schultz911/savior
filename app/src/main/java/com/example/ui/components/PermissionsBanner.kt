package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioCardShape
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioGoldNotes
import com.example.ui.theme.SavioGoldNotesBg
import com.example.ui.theme.SavioGoldNotesBorder
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.StatusActiveGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val RESCAN_HOLD_MILLIS = 1_500

@Composable
fun ScanInboxButton(
    isSyncing: Boolean,
    onSyncInbox: () -> Unit,
    onResetAndRescan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val isReducedMotion = com.example.ui.theme.rememberIsReducedMotion()
    var progress by remember { mutableFloatStateOf(0f) }
    val scanInbox by rememberUpdatedState(onSyncInbox)
    val resetAndRescan by rememberUpdatedState(onResetAndRescan)
    var isHolding by remember { mutableStateOf(false) }

    val fillColor = com.example.ui.theme.SavioAccentText.copy(alpha = 0.35f)
    Box(
        modifier = modifier
            .testTag("sync_inbox_button")
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = "Scan SMS inbox") {
                    if (!isSyncing) onSyncInbox()
                    true
                }
                onLongClick(label = "Reset and rescan inbox") {
                    if (!isSyncing) onResetAndRescan()
                    true
                }
            }
            .clip(RoundedCornerShape(20.dp))
            .border(
                width = 1.dp,
                color = if (isHolding) com.example.ui.theme.SavioAccentText else SavioEmeraldBorder,
                shape = RoundedCornerShape(20.dp)
            )
            .background(SavioEmeraldContainer)
            .drawBehind {
                val p = progress
                if (p > 0f) {
                    drawRect(
                        color = fillColor,
                        size = Size(size.width * p, size.height)
                    )
                }
            }
            .pointerInput(isSyncing, isReducedMotion) {
                if (isSyncing) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isHolding = true
                    var completed = false
                    val progressJob = if (isReducedMotion) null else scope.launch {
                        val motionScale = coroutineContext[MotionDurationScale]
                        while (progress < 1f) {
                            withFrameNanos {
                                val elapsed = SystemClock.uptimeMillis() - down.uptimeMillis
                                progress = if (motionScale?.scaleFactor == 0f) 0f else {
                                    (elapsed.toFloat() / RESCAN_HOLD_MILLIS).coerceIn(0f, 1f)
                                }
                            }
                        }
                    }
                    val holdJob = scope.launch {
                        val deadline = down.uptimeMillis + RESCAN_HOLD_MILLIS
                        delay((deadline - SystemClock.uptimeMillis()).coerceAtLeast(0L))
                        completed = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        resetAndRescan()
                    }
                    val up = try {
                        waitForUpOrCancellation()
                    } finally {
                        holdJob.cancel()
                        progressJob?.cancel()
                        isHolding = false
                        progress = 0f
                    }

                    if (up != null && !completed && up.uptimeMillis - down.uptimeMillis < RESCAN_HOLD_MILLIS / 4) {
                        scanInbox()
                    }
                }
            }
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Sync,
                contentDescription = "Sync",
                tint = com.example.ui.theme.SavioAccentText,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = when {
                    isSyncing -> "Scanning…"
                    isHolding -> "Hold to Rescan…"
                    else -> "Scan Inbox"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = com.example.ui.theme.SavioAccentText
            )
        }
    }
}

@Composable
fun PermissionsBanner(
    hasSmsPermissions: Boolean,
    hasNotificationPermission: Boolean,
    isSyncing: Boolean,
    onRequestPermissions: () -> Unit,
    onSyncInbox: () -> Unit,
    onResetAndRescan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allGranted = hasSmsPermissions && hasNotificationPermission
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("permissions_banner"),
        shape = SavioCardShape,
        colors = CardDefaults.cardColors(containerColor = GlassCardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(
            1.dp,
            if (allGranted) GlassCardBorder else SavioGoldNotesBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (allGranted) SavioEmeraldContainer else SavioGoldNotesBg,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (allGranted) Icons.Default.CheckCircle else Icons.Default.Shield,
                                contentDescription = null,
                                tint = if (allGranted) StatusActiveGreen else SavioGoldNotes,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (allGranted) "SMS Listener Active" else "Enable Live SMS Sync",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark
                    )
                }

                if (hasSmsPermissions) {
                    Spacer(modifier = Modifier.width(8.dp))
                    ScanInboxButton(
                        isSyncing = isSyncing,
                        onSyncInbox = onSyncInbox,
                        onResetAndRescan = onResetAndRescan
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (allGranted) {
                    "Listening for bank SMS in real time. If you add an OpenRouter key, eligible bank alerts are sent in full. Tap Scan Inbox to sync, or press and hold to rebuild the selected month from SMS."
                } else {
                    "Grant SMS and Notification permissions so the app can automatically detect bank alerts and show your live monthly spend in the status bar."
                },
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                color = SavioSlateBody
            )

            if (!allGranted) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onRequestPermissions,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SavioEmerald,
                        contentColor = SavioOnAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("grant_permissions_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MarkEmailRead,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Grant SMS & Notification Permissions",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
