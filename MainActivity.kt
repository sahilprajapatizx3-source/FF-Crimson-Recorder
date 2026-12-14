package com.ffrecorder.crimson

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ffrecorder.crimson.service.FloatingBubbleService
import com.ffrecorder.crimson.service.GameplayRecorderService
import com.ffrecorder.crimson.ui.theme.*
import com.ffrecorder.crimson.utils.BoostAndCleanManager
import com.ffrecorder.crimson.utils.ThermalGuardManager
import com.ffrecorder.crimson.utils.ThermalZone
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BlackRedTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DarkCarbonBg
                ) {
                    CrimsonProDashboard()
                }
            }
        }
    }
}

@Composable
fun CrimsonProDashboard() {
    val context = LocalContext.current
    val isRecording by GameplayRecorderService.isRecording.collectAsState()
    val isPaused by GameplayRecorderService.isPaused.collectAsState()
    val highlights by GameplayRecorderService.highlightTimestamps.collectAsState()

    var healthReport by remember { mutableStateOf(BoostAndCleanManager.getDeviceHealth(context)) }
    var use1080p by remember { mutableStateOf(false) } // Default 720p Cool for zero heat
    var selectedFps by remember { mutableIntStateOf(60) }
    var micEnabled by remember { mutableStateOf(true) }
    var zeroHeatLock by remember { mutableStateOf(true) }
    var autoLaunchFF by remember { mutableStateOf(true) }
    var statusBanner by remember { mutableStateOf("Zero-Heat Engine Armed • Ready for Rank") }
    var recentClips by remember { mutableStateOf(BoostAndCleanManager.loadRecentClips(context)) }

    val thermalProfile = remember(use1080p, selectedFps, zeroHeatLock, isRecording) {
        ThermalGuardManager.getOptimalThermalProfile(
            context = context,
            userRequested1080p = use1080p,
            userRequestedFps = selectedFps,
            zeroHeatLock = zeroHeatLock
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val activeThermal = ThermalGuardManager.getOptimalThermalProfile(
                context, use1080p, selectedFps, zeroHeatLock
            )
            val startIntent = Intent(context, GameplayRecorderService::class.java).apply {
                action = GameplayRecorderService.ACTION_START
                putExtra(GameplayRecorderService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(GameplayRecorderService.EXTRA_DATA_INTENT, result.data)
                putExtra(GameplayRecorderService.EXTRA_WIDTH, activeThermal.safeWidth)
                putExtra(GameplayRecorderService.EXTRA_HEIGHT, activeThermal.safeHeight)
                putExtra(GameplayRecorderService.EXTRA_FPS, activeThermal.safeFps)
                putExtra(GameplayRecorderService.EXTRA_BITRATE_MBPS, activeThermal.safeBitrateMbps)
                putExtra(GameplayRecorderService.EXTRA_MIC, micEnabled)
            }
            ContextCompat.startForegroundService(context, startIntent)

            if (Settings.canDrawOverlays(context)) {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, FloatingBubbleService::class.java)
                )
            }

            if (autoLaunchFF) {
                val launched = BoostAndCleanManager.launchFreeFireGame(context)
                statusBanner = if (launched) "REC LIVE • Launching Free Fire..." else "REC LIVE • Open Free Fire now"
            } else {
                statusBanner = "REC LIVE • ${activeThermal.safeHeight}p @ ${activeThermal.safeFps}FPS"
            }
        }
    }

    LaunchedEffect(Unit) {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "FF CRIMSON PRO",
                            color = FFRedAccent,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.5.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = when (thermalProfile.zone) {
                                ThermalZone.ICE_COOL -> EmeraldSafe.copy(alpha = 0.18f)
                                ThermalZone.BALANCED -> AmberWarn.copy(alpha = 0.18f)
                                ThermalZone.THROTTLE_GUARD -> FFRedAccent.copy(alpha = 0.22f)
                            },
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = thermalProfile.zone.label,
                                color = when (thermalProfile.zone) {
                                    ThermalZone.ICE_COOL -> EmeraldSafe
                                    ThermalZone.BALANCED -> AmberWarn
                                    ThermalZone.THROTTLE_GUARD -> FFRedAccent
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(text = statusBanner, color = MutedGrayText, fontSize = 12.sp)
                }

                IconButton(
                    onClick = {
                        val (freed, report) = BoostAndCleanManager.runPreMatchBoost(context)
                        healthReport = report
                        recentClips = BoostAndCleanManager.loadRecentClips(context)
                        statusBanner = "RAM Trimmed & ${freed / 1024}KB Cache Cleaned"
                    },
                    modifier = Modifier
                        .background(CrimsonCard, CircleShape)
                        .border(1.dp, FFRedAccent, CircleShape)
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = "Boost", tint = FFRedAccent)
                }
            }
        }

        // 2. Thermal & Storage Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CrimsonCard),
                border = BorderStroke(1.dp, CrimsonCardBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricItem(
                            label = "BATTERY TEMP",
                            value = String.format(Locale.US, "%.1f°C", thermalProfile.batteryTempC),
                            valueColor = if (thermalProfile.batteryTempC >= 40.5f) FFRedAccent else EmeraldSafe
                        )
                        MetricItem(
                            label = "FREE STORAGE",
                            value = String.format(Locale.US, "%.1f GB", healthReport.freeStorageGb),
                            valueColor = if (healthReport.isLowStorage) FFRedAccent else PureWhiteText
                        )
                        MetricItem(
                            label = "ACTIVE BITRATE",
                            value = "${thermalProfile.safeBitrateMbps} Mbps",
                            valueColor = PureWhiteText
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = thermalProfile.advice,
                        color = MutedGrayText,
                        fontSize = 11.sp
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = CrimsonCardBorder
                    )

                    ToggleRow(
                        title = "Zero-Heat Smart Cap (Auto-Cool Mode)",
                        checked = zeroHeatLock,
                        onCheckedChange = { zeroHeatLock = it }
                    )
                    ToggleRow(
                        title = "Auto-Launch Free Fire on Record",
                        checked = autoLaunchFF,
                        onCheckedChange = { autoLaunchFF = it }
                    )

                    TextButton(
                        onClick = { BoostAndCleanManager.openSystemStorageCleaner(context) },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(
                            Icons.Default.CleaningServices,
                            contentDescription = null,
                            tint = FFRedAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Deep Clean System Storage", color = FFRedAccent, fontSize = 12.sp)
                    }
                }
            }
        }

        // 3. Center Record Trigger
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(156.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(FFRedGlow, Color.Transparent)))
                        .border(3.dp, FFRedAccent, CircleShape)
                        .clickable {
                            if (isRecording) {
                                context.startService(
                                    Intent(context, GameplayRecorderService::class.java).apply {
                                        action = GameplayRecorderService.ACTION_STOP
                                    }
                                )
                                context.stopService(Intent(context, FloatingBubbleService::class.java))
                                healthReport = BoostAndCleanManager.getDeviceHealth(context)
                                recentClips = BoostAndCleanManager.loadRecentClips(context)
                                statusBanner = "Saved to Movies/FFCrimsonRecorder"
                            } else {
                                if (!Settings.canDrawOverlays(context)) {
                                    Toast.makeText(
                                        context,
                                        "Allow Floating Overlay for In-Game Controls",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                    return@clickable
                                }

                                val (_, updatedReport) = BoostAndCleanManager.runPreMatchBoost(context)
                                healthReport = updatedReport

                                val projManager = context.getSystemService(MediaProjectionManager::class.java)
                                screenCaptureLauncher.launch(projManager.createScreenCaptureIntent())
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                            contentDescription = "Record",
                            tint = FFRedAccent,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = when {
                                isRecording && isPaused -> "PAUSED • STOP"
                                isRecording -> "STOP & SAVE"
                                else -> "BOOST & PLAY"
                            },
                            color = PureWhiteText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // 4. Performance Presets
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CrimsonCard),
                border = BorderStroke(1.dp, CrimsonCardBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "ENCODER PRESETS",
                        color = MutedGrayText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !use1080p,
                            onClick = { use1080p = false },
                            label = { Text("720p Ice") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FFRedAccent,
                                selectedLabelColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = use1080p,
                            onClick = { use1080p = true },
                            label = { Text("1080p HD") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FFRedAccent,
                                selectedLabelColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = true,
                            onClick = { selectedFps = if (selectedFps == 60) 90 else 60 },
                            label = { Text("$selectedFps FPS") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FFRedAccent,
                                selectedLabelColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = micEnabled,
                            onClick = { micEnabled = !micEnabled },
                            label = { Text(if (micEnabled) "Mic On" else "Mute") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FFRedAccent,
                                selectedLabelColor = Color.White
                            )
                        )
                    }

                    if (highlights.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Clutch Timestamps: ${highlights.joinToString(" • ")}",
                            color = EmeraldSafe,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // 5. Recent Recorded Clips Section
        item {
            Text(
                text = "RECENT GAMEPLAY CLIPS (${recentClips.size})",
                color = MutedGrayText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (recentClips.isEmpty()) {
            item {
                Text(
                    text = "No clips yet. Tap BOOST & PLAY to record your first Free Fire match.",
                    color = MutedGrayText,
                    fontSize = 12.sp
                )
            }
        } else {
            items(recentClips) { clip ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CrimsonCard),
                    border = BorderStroke(1.dp, CrimsonCardBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = clip.name,
                                color = PureWhiteText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.1f MB • %02d:%02d",
                                    clip.sizeMb,
                                    clip.durationSec / 60,
                                    clip.durationSec % 60
                                ),
                                color = MutedGrayText,
                                fontSize = 11.sp
                            )
                        }

                        Row {
                            IconButton(onClick = {
                                val playIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(clip.uri, "video/mp4")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(playIntent)
                            }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = PureWhiteText)
                            }
                            IconButton(onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "video/mp4"
                                    putExtra(Intent.EXTRA_STREAM, clip.uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Free Fire Clip"))
                            }) {
                                Icon(Icons.Default.Share, contentDescription = "Share", tint = FFRedAccent)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, color = PureWhiteText, fontSize = 12.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = FFRedAccent
            )
        )
    }
}

@Composable
fun MetricItem(label: String, value: String, valueColor: Color) {
    Column {
        Text(text = label, color = MutedGrayText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(
            text = value,
            color = valueColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
