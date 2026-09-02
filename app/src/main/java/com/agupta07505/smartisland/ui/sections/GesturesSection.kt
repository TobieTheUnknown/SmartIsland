/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui.sections

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun GesturesSection() {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showTutorial by remember { mutableStateOf(false) }
    val tabs = listOf(
        "1. Tap",
        "2. Hold",
        "3. Swipe Up",
        "4. Swipe Down",
        "5. Swipe Left/Right"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Quick Reference Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Gesture,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Smart Island Gesture Guide",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "One consistent gesture language for notifications and app shortcuts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                OutlinedButton(
                    onClick = { showTutorial = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Replay interactive tutorial")
                }

                // Summary Row Chips
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GestureSummaryBadge(icon = Icons.Rounded.TouchApp, label = "Tap", sub = "Full screen", color = Color(0xFF38BDF8), modifier = Modifier.weight(1f))
                        GestureSummaryBadge(icon = Icons.Rounded.TouchApp, label = "Hold", sub = "Split screen", color = Color(0xFF6366F1), modifier = Modifier.weight(1f))
                        GestureSummaryBadge(icon = Icons.Rounded.ArrowDownward, label = "Swipe ↓", sub = "Window", color = Color(0xFF10B981), modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GestureSummaryBadge(icon = Icons.Rounded.ArrowUpward, label = "Swipe ↑", sub = "Read / dismiss", color = Color(0xFF38BDF8), modifier = Modifier.weight(1f))
                        GestureSummaryBadge(icon = Icons.Rounded.Swipe, label = "Swipe ↔", sub = "Switch", color = Color(0xFFA855F7), modifier = Modifier.weight(1f))
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // Scrollable Tabs for Selecting Each Gesture Guide
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 0.dp,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            tabs.forEachIndexed { index, label ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = label,
                            fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    }
                )
            }
        }

        // Detailed Text Step-by-Step Instructions for Selected Gesture
        when (selectedTab) {
            0 -> GestureDetailCard(
                gestureNumber = "Gesture 1 of 5",
                gestureName = "Single Tap / Click",
                actionBadge = "Open Full Screen",
                badgeColor = Color(0xFF38BDF8),
                icon = Icons.Rounded.TouchApp,
                overview = "Tap the collapsed island to expand it. Once expanded, tap a notification or an app shortcut to open its app full screen.",
                steps = listOf(
                    "Collapsed island: tap the pill once to reveal notifications or the app dock.",
                    "Expanded island: tap the main notification area or an app icon without dragging.",
                    "Result: the selected app opens full screen and Smart Island collapses.",
                    "To close without opening: tap anywhere outside the expanded island."
                ),
                proTip = "When 'Hide when idle' is enabled, tapping the camera cutout region still awakens the pill and opens your favorite app shortcuts."
            )
            1 -> GestureDetailCard(
                gestureNumber = "Gesture 2 of 5",
                gestureName = "Long Press",
                actionBadge = "Open in Split Screen",
                badgeColor = Color(0xFF6366F1),
                icon = Icons.Rounded.TouchApp,
                overview = "Use the same long-press gesture on a notification or dock app to request split screen.",
                steps = listOf(
                    "Touch Position: press the notification body or the desired app icon.",
                    "Hold Duration: keep holding until the haptic confirmation.",
                    "Release without swiping.",
                    "Result: Android opens the selected app beside the current app when split screen is supported."
                ),
                proTip = "Split-screen availability depends on the selected app and your device ROM."
            )
            2 -> GestureDetailCard(
                gestureNumber = "Gesture 3 of 5",
                gestureName = "Quick Swipe Up",
                actionBadge = "Dismiss Notification / Collapse Apps",
                badgeColor = Color(0xFFEF4444),
                icon = Icons.Rounded.ArrowUpward,
                overview = "On a notification, run the configured Mark Read or Dismiss action on only the active card. On a dock app, collapse Smart Island without launching anything.",
                steps = listOf(
                    "Touch Position: touch the expanded notification card or the desired app icon.",
                    "Finger Motion: swipe upward toward the top bezel. The app or notification follows your finger while a colored action target appears underneath.",
                    "Threshold: continue until the haptic confirmation, then release.",
                    "Result: Smart Island performs the real app action when Mark Read is available, or dismisses that notification, then shows the next card. Two short pulses confirm Read; one confirms Dismiss."
                ),
                proTip = "If you release your finger before reaching the swipe threshold, spring physics smoothly restores the card back to center."
            )
            3 -> GestureDetailCard(
                gestureNumber = "Gesture 4 of 5",
                gestureName = "Swipe Down",
                actionBadge = "Open in Floating Window",
                badgeColor = Color(0xFF10B981),
                icon = Icons.Rounded.ArrowDownward,
                overview = "Swipe down on either a notification or a dock app to open it in a freeform window.",
                steps = listOf(
                    "Touch Position: Touch the expanded notification body or the desired dock icon.",
                    "Finger Motion: Drag or swipe downward toward the center of your screen by at least 48dp.",
                    "Release: release after the haptic confirmation.",
                    "Visual Response: the card follows the finger, scales subtly and reveals a green window target before Smart Island launches freeform mode."
                ),
                proTip = "Freeform floating window mode works best when Shizuku service is running or on Android ROMs with native freeform multi-window enabled."
            )
            4 -> GestureDetailCard(
                gestureNumber = "Gesture 5 of 5",
                gestureName = "Swipe Left / Right",
                actionBadge = "Axis Locked",
                badgeColor = Color(0xFFA855F7),
                icon = Icons.Rounded.Swipe,
                overview = "Horizontal motion is locked out of the vertical gesture system, so a diagonal swipe cannot dismiss a card or open a window by accident.",
                steps = listOf(
                    "Start moving at least 12dp before Smart Island chooses an axis.",
                    "A clearly horizontal gesture is ignored by the card action layer.",
                    "A clearly vertical gesture is the only one that can dismiss or open freeform.",
                    "On the music timeline, only a clearly horizontal drag seeks."
                ),
                proTip = "Keep the first part of your swipe deliberately vertical for a card action, or deliberately horizontal to seek in media."
            )
        }
    }

    if (showTutorial) {
        NotificationTutorialDialog(onDismiss = { showTutorial = false })
    }
}

@Composable
private fun NotificationTutorialDialog(onDismiss: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val pages = listOf(
        Triple("Welcome to Smart Island", "The pill gathers apps, notifications and media. Tap it to expand; tap outside it to close.", Icons.Rounded.Notifications),
        Triple("One card, four gestures", "Tap: full screen. Hold: split screen. Swipe down: window. Swipe up: Mark Read or dismiss exactly this notification, depending on Settings.", Icons.Rounded.TouchApp),
        Triple("Media stays predictable", "Drag the timeline horizontally to seek. Vertical card gestures are locked away from the timeline, so they do not move playback.", Icons.Rounded.MusicNote),
        Triple("Make it yours", "Apps & Notifications controls which apps are excluded. App Shortcuts configures the dock. Widgets configures pages. Gesture Guide is always available here.", Icons.Rounded.Settings)
    )
    val page = pages[step]
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Smart Island tutorial ${step + 1}/${pages.size}") },
        text = {
            Card(shape = RoundedCornerShape(18.dp)) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(page.third, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(page.first, fontWeight = FontWeight.Bold)
                        Text(page.second, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        dismissButton = {
            if (step > 0) TextButton(onClick = { step -= 1 }) { Text("Back") }
        },
        confirmButton = {
            Button(onClick = { if (step == pages.lastIndex) onDismiss() else step += 1 }) {
                Text(if (step == pages.lastIndex) "Done" else "Next")
            }
        }
    )
}

@Composable
private fun GestureSummaryBadge(
    icon: ImageVector,
    label: String,
    sub: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color)
            Text(sub, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GestureDetailCard(
    gestureNumber: String,
    gestureName: String,
    actionBadge: String,
    badgeColor: Color,
    icon: ImageVector,
    overview: String,
    steps: List<String>,
    proTip: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(24.dp))
                    }
                    Column {
                        Text(
                            text = gestureNumber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                        Text(
                            text = gestureName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.3f))
                ) {
                    Text(
                        text = actionBadge,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Overview
            Text(
                text = overview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // Step-by-Step Instructions
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "How to Perform This Gesture:",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                steps.forEachIndexed { index, step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(badgeColor.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Pro Tip Box
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Rounded.Lightbulb,
                        contentDescription = "Pro Tip",
                        tint = Color(0xFFFACC15),
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "PRO TIP",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFACC15)
                        )
                        Text(
                            text = proTip,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}
