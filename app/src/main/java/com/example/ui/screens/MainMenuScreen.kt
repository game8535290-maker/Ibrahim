package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GameMode
import com.example.data.model.MissionProgress
import com.example.data.model.OwnedCar
import com.example.data.model.UserProfile
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldGo
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RacingOrange
import com.example.ui.theme.TelemetryCyan
import com.example.ui.theme.VipGold
import com.example.ui.theme.VipGoldBright
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainMenuScreen(
    profile: UserProfile,
    activeCar: OwnedCar,
    ownedCount: Int,
    missions: List<MissionProgress>,
    onStartMode: (GameMode) -> Unit,
    onOpenGarage: () -> Unit,
    onOpenSettings: () -> Unit,
    onExitApp: () -> Unit
) {
    var showModePicker by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_banner),
            contentDescription = "Apex Drive scenic city bridge backdrop",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xEE070B12), Color(0xBB070B12), Color(0x88070B12))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Status Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("APEX DRIVE", style = MaterialTheme.typography.headlineMedium, color = VipGoldBright)
                        Surface(
                            color = VipGold.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, VipGold.copy(alpha = 0.65f))
                        ) {
                            Text(
                                "VIP EDITION",
                                style = MaterialTheme.typography.labelLarge,
                                color = VipGoldBright,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Driver: ${profile.displayName}  •  XP ${profile.xp}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BrushedSilver
                    )
                }
                Surface(
                    color = CarbonElevated.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, VipGold.copy(alpha = 0.78f))
                ) {
                    Text(
                        text = "${profile.credits} CR",
                        style = MaterialTheme.typography.labelLarge,
                        color = VipGoldBright,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Center Active Car Card & Primary Menu Buttons
            val pulseTransition = rememberInfiniteTransition(label = "vip_play_pulse")
            val playPulse by pulseTransition.animateFloat(
                initialValue = 1.0f,
                targetValue = 1.028f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1150, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "scale"
            )
            val glowAlpha by pulseTransition.animateFloat(
                initialValue = 0.45f,
                targetValue = 0.95f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1150, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "glow"
            )

            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val spec = activeCar.spec()
                Card(
                    colors = CardDefaults.cardColors(containerColor = CarbonSurface.copy(alpha = 0.92f)),
                    border = BorderStroke(1.dp, VipGold.copy(alpha = 0.48f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ACTIVE GARAGE VEHICLE", style = MaterialTheme.typography.labelLarge, color = ElectricBlue)
                            Spacer(Modifier.height(4.dp))
                            Text(spec.name, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(
                                "${spec.category.label} • ${spec.maxHorsepower.toInt()} HP • ${spec.topSpeedKmh.toInt()} KM/H",
                                style = MaterialTheme.typography.bodyMedium,
                                color = BrushedSilver
                            )
                        }
                        Surface(
                            color = CarbonElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, VipGold.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = VipGoldBright, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("$ownedCount Cars", style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                        }
                    }
                }

                // Animated Gold VIP PLAY Button
                Surface(
                    onClick = { showModePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, VipGoldBright.copy(alpha = glowAlpha)),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .scale(playPulse)
                        .shadow(14.dp, RoundedCornerShape(14.dp), ambientColor = VipGold, spotColor = VipGoldBright)
                        .testTag("menu_play_button")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.horizontalGradient(listOf(VipGold, VipGoldBright, RacingOrange))),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "PLAY OPEN WORLD & MODES",
                                style = MaterialTheme.typography.titleMedium,
                                color = ObsidianBg,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onOpenGarage,
                        colors = ButtonDefaults.buttonColors(containerColor = CarbonElevated, contentColor = Color.White),
                        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("menu_garage_button")
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("3D GARAGE", style = MaterialTheme.typography.titleMedium)
                    }

                    Button(
                        onClick = onOpenSettings,
                        colors = ButtonDefaults.buttonColors(containerColor = CarbonElevated, contentColor = Color.White),
                        border = BorderStroke(1.dp, VipGold.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("menu_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = VipGoldBright, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("SETTINGS", style = MaterialTheme.typography.titleMedium)
                    }
                }

                OutlinedButton(
                    onClick = onExitApp,
                    border = BorderStroke(1.dp, CarbonBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("menu_exit_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = BrushedSilver)
                    Spacer(Modifier.width(8.dp))
                    Text("EXIT GAME", style = MaterialTheme.typography.labelLarge, color = BrushedSilver)
                }
            }
        }

        if (showModePicker) {
            ModalBottomSheet(
                onDismissRequest = { showModePicker = false },
                containerColor = CarbonSurface
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text("SELECT DRIVING MODE", style = MaterialTheme.typography.headlineMedium, color = VipGoldBright)
                    Text(
                        "All modes feature live AI traffic, dynamic weather, day/night cycle & full 3D open world.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BrushedSilver
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.height(420.dp)
                    ) {
                        items(GameMode.entries) { mode ->
                            val prog = missions.firstOrNull { it.modeId == mode.id }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = CarbonElevated),
                                border = BorderStroke(1.dp, if (mode == GameMode.DRIFT_CHALLENGE) VipGold.copy(alpha = 0.65f) else CarbonBorder),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showModePicker = false
                                        onStartMode(mode)
                                    }
                                    .testTag("mode_card_${mode.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(mode.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                        Text(mode.subtitle, style = MaterialTheme.typography.bodyMedium, color = BrushedSilver)
                                        Spacer(Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("+${mode.rewardCredits} CR", style = MaterialTheme.typography.labelLarge, color = EmeraldGo)
                                            if (prog != null && prog.bestTimeSec > 0) {
                                                Text(
                                                    "Best: ${String.format("%.1fs", prog.bestTimeSec)}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = ElectricBlue
                                                )
                                            }
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Row {
                                            val stars = prog?.stars ?: 0
                                            repeat(3) { idx ->
                                                Icon(
                                                    Icons.Default.Star,
                                                    contentDescription = null,
                                                    tint = if (idx < stars) VipGoldBright else CarbonBorder,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = VipGold, modifier = Modifier.size(20.dp))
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

@Composable
fun LoadingWorldScreen(
    mode: GameMode,
    carName: String,
    onLoaded: () -> Unit
) {
    var progress by remember { mutableFloatStateOf(0.05f) }
    val animProg by animateFloatAsState(targetValue = progress, animationSpec = tween(250), label = "load")
    val stage = when {
        animProg < 0.35f -> "Building 3D Open World Roads, Bridges & Mountains..."
        animProg < 0.70f -> "Spawning AI Traffic, Pedestrians & Weather Shaders..."
        else -> "Calibrating Vehicle Physics & Audio Synthesizer for $carName..."
    }

    LaunchedEffect(mode) {
        delay(220)
        progress = 0.42f
        delay(260)
        progress = 0.80f
        delay(280)
        progress = 1.0f
        delay(220)
        onLoaded()
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_banner),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(modifier = Modifier.fillMaxSize().background(Color(0xD8070B12)))
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
        ) {
            Text(mode.title.uppercase(), style = MaterialTheme.typography.headlineMedium, color = VipGoldBright)
            Spacer(Modifier.height(4.dp))
            Text(stage, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { animProg },
                color = VipGoldBright,
                trackColor = CarbonElevated,
                modifier = Modifier.fillMaxWidth().height(8.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Tip: Pull into any Petrol Station bay to refuel and repair vehicle damage.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
