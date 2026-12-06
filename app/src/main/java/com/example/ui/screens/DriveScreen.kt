package com.example.ui.screens

import android.opengl.GLSurfaceView
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.CameraMode
import com.example.data.model.ControlMode
import com.example.data.model.GameMode
import com.example.data.model.GraphicsQuality
import com.example.data.model.OwnedCar
import com.example.data.model.TransmissionMode
import com.example.data.model.UserProfile
import com.example.engine.audio.SoundEngine
import com.example.engine.physics.DriverInput
import com.example.engine.render.GameRenderer
import com.example.engine.render.HudSnapshot
import com.example.ui.components.ArrowSteeringPad
import com.example.ui.components.DrivingPedalsCluster
import com.example.ui.components.HoldTouchButton
import com.example.ui.components.MinimapWidget
import com.example.ui.components.SteeringWheelPad
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonBrake
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldGo
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RacingOrange
import com.example.ui.theme.TelemetryCyan
import com.example.ui.theme.VipGold
import com.example.ui.theme.VipGoldBright

@Composable
fun DriveScreen(
    profile: UserProfile,
    car: OwnedCar,
    mode: GameMode,
    onMissionComplete: (elapsedSec: Float, stars: Int, rewardCredits: Int, damage: Float, fuel: Float, odometerKm: Float) -> Unit,
    onExitToMenu: (damage: Float, fuel: Float, odometerKm: Float, driftBonusCredits: Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val soundEngine = remember {
        SoundEngine().apply {
            masterVolume = profile.masterVolume.toFloat()
            musicVolume = profile.musicVolume.toFloat()
            sfxVolume = profile.sfxVolume.toFloat()
        }
    }

    var hud by remember { mutableStateOf(HudSnapshot()) }
    var isPaused by remember { mutableStateOf(false) }
    var controlMode by remember(profile.controlMode) { mutableStateOf(ControlMode.fromRaw(profile.controlMode)) }
    val transmissionMode = remember(profile.transmissionMode) { TransmissionMode.fromRaw(profile.transmissionMode) }

    var missionRewardShown by remember { mutableStateOf<Triple<Float, Int, Int>?>(null) }

    val renderer = remember(car.id, mode) {
        GameRenderer(
            initialCar = car,
            initialMode = mode,
            initialQuality = GraphicsQuality.fromRaw(profile.graphicsQuality),
            transmissionMode = transmissionMode,
            absEnabled = profile.absEnabled,
            tcsEnabled = profile.tcsEnabled,
            soundEngine = soundEngine,
            onHudUpdate = { hud = it },
            onMissionFinished = { _, elapsed, stars, reward, dmg, fuel, odo ->
                missionRewardShown = Triple(elapsed, stars, reward)
                onMissionComplete(elapsed, stars, reward, dmg, fuel, odo)
            }
        )
    }

    // Input state
    var touchThrottle by remember { mutableStateOf(false) }
    var touchBrake by remember { mutableStateOf(false) }
    var touchHandbrake by remember { mutableStateOf(false) }
    var touchReverse by remember { mutableStateOf(false) }
    var touchHorn by remember { mutableStateOf(false) }
    var wheelSteer by remember { mutableFloatStateOf(0f) }
    var arrowLeft by remember { mutableStateOf(false) }
    var arrowRight by remember { mutableStateOf(false) }

    var keyW by remember { mutableStateOf(false) }
    var keyS by remember { mutableStateOf(false) }
    var keyA by remember { mutableStateOf(false) }
    var keyD by remember { mutableStateOf(false) }
    var keySpace by remember { mutableStateOf(false) }
    var keyHorn by remember { mutableStateOf(false) }

    LaunchedEffect(
        touchThrottle, touchBrake, touchHandbrake, touchReverse, touchHorn,
        wheelSteer, arrowLeft, arrowRight,
        keyW, keyS, keyA, keyD, keySpace, keyHorn
    ) {
        val steerVal = when {
            keyA -> -1f
            keyD -> 1f
            arrowLeft -> -1f
            arrowRight -> 1f
            else -> wheelSteer
        }
        renderer.setInput(
            DriverInput(
                throttle = if (touchThrottle || keyW) 1f else 0f,
                brake = if (touchBrake || keyS) 1f else 0f,
                reverse = touchReverse,
                handbrake = touchHandbrake || keySpace,
                steer = steerVal,
                hornPressed = touchHorn || keyHorn
            )
        )
    }

    LaunchedEffect(isPaused) {
        renderer.isPaused = isPaused
    }

    var glView by remember { mutableStateOf<GLSurfaceView?>(null) }
    DisposableEffect(Unit) {
        soundEngine.start()
        onDispose {
            glView?.onPause()
            soundEngine.stop()
        }
    }

    BackHandler {
        isPaused = !isPaused
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try { focusRequester.requestFocus() } catch (_: Exception) {}
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { ev ->
                val down = ev.type == KeyEventType.KeyDown
                when (ev.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> { keyW = down; true }
                    KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> { keyS = down; true }
                    KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> { keyA = down; true }
                    KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> { keyD = down; true }
                    KeyEvent.KEYCODE_SPACE -> { keySpace = down; true }
                    KeyEvent.KEYCODE_H -> { keyHorn = down; true }
                    KeyEvent.KEYCODE_R -> { if (down) touchReverse = !touchReverse; true }
                    KeyEvent.KEYCODE_C -> { if (down) renderer.cycleCamera(); true }
                    KeyEvent.KEYCODE_L -> { if (down) renderer.toggleHeadlights(); true }
                    KeyEvent.KEYCODE_E -> { if (down) renderer.shiftUp(); true }
                    KeyEvent.KEYCODE_Q -> { if (down) renderer.shiftDown(); true }
                    KeyEvent.KEYCODE_ESCAPE -> { if (down) isPaused = !isPaused; true }
                    else -> false
                }
            }
    ) {
        // 3D OpenGL ES Viewport
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    glView = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        if (renderer.cameraMode == CameraMode.FREE_ORBIT) {
                            change.consume()
                            renderer.addOrbitDelta(drag.x, drag.y)
                        }
                    }
                }
        )

        // HUD Overlay
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Minimap + Mission / Zone / Weather + Camera & Pause
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                MinimapWidget(hud = hud)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                ) {
                    Surface(
                        color = CarbonSurface.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, VipGold.copy(alpha = 0.52f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(hud.zoneName, style = MaterialTheme.typography.labelLarge, color = ElectricBlue)
                            if (mode == GameMode.DRIFT_CHALLENGE && !hud.missionCompleted) {
                                val rem = (75f - hud.missionElapsedSec).coerceAtLeast(0f)
                                Text(
                                    "DRIFT ${hud.driftScore} / 3500 • ${String.format("%.1fs", rem)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VipGoldBright
                                )
                            } else if (hud.totalCheckpoints > 0 && !hud.missionCompleted) {
                                Text(
                                    "CP ${hud.activeCheckpointIndex + 1}/${hud.totalCheckpoints}: ${hud.activeCheckpointLabel ?: ""} • ${String.format("%.1fs", hud.missionElapsedSec)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VipGoldBright
                                )
                            } else {
                                val hr = hud.timeOfDayHours.toInt()
                                val min = ((hud.timeOfDayHours - hr) * 60).toInt()
                                Text(
                                    "${String.format("%02d:%02d", hr, min)} • ${hud.weather.label} • Drift ${hud.driftScore}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (hud.nearServiceName != null) {
                        Surface(
                            color = EmeraldGo.copy(alpha = 0.90f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (hud.nearPetrolStation) "⛽ ${hud.nearServiceName} — Slow down to Refuel & Repair" else "📍 ${hud.nearServiceName}",
                                style = MaterialTheme.typography.labelLarge,
                                color = ObsidianBg,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            color = CarbonSurface.copy(alpha = 0.84f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CarbonBorder),
                            onClick = { renderer.cycleCamera() },
                            modifier = Modifier.testTag("camera_switch_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = "Switch Camera", tint = TelemetryCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(hud.cameraMode.shortLabel, style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                        }

                        Surface(
                            color = CarbonSurface.copy(alpha = 0.84f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CarbonBorder),
                            onClick = { isPaused = true },
                            modifier = Modifier.testTag("pause_button")
                        ) {
                            Icon(
                                Icons.Default.Pause,
                                contentDescription = "Pause",
                                tint = Color.White,
                                modifier = Modifier.padding(8.dp).size(22.dp)
                            )
                        }
                    }

                    // Weather / Day-Night / Car Quick Toggles
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        QuickChip("WX") { renderer.cycleWeather() }
                        QuickChip("TIME") { renderer.advanceTimeOfDay(3f) }
                        QuickChip("LGT", hud.headlightsOn) { renderer.toggleHeadlights() }
                        QuickChip("◀", hud.leftIndicatorOn) { renderer.toggleLeftIndicator() }
                        QuickChip("▶", hud.rightIndicatorOn) { renderer.toggleRightIndicator() }
                        HoldTouchButton(
                            onPressedChange = { touchHorn = it },
                            color = CarbonSurface,
                            modifier = Modifier.size(width = 44.dp, height = 30.dp)
                        ) {
                            Text("HRN", style = MaterialTheme.typography.labelLarge, color = AmberWarn, fontSize = 11.sp)
                        }
                    }
                }
            }

            // Bottom Row: Steering Controls + Telemetry Cluster + Pedals
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickChip(if (controlMode == ControlMode.WHEEL) "ARROWS" else "WHEEL") {
                            controlMode = if (controlMode == ControlMode.WHEEL) ControlMode.ARROWS else ControlMode.WHEEL
                            wheelSteer = 0f
                        }
                        QuickChip("DOORS", hud.doorsOpen) { renderer.toggleDoors() }
                        QuickChip("HOOD", hud.hoodOpen) { renderer.toggleHood() }
                        QuickChip("ENG", hud.engineRunning) { renderer.toggleEngine() }
                    }
                    if (controlMode == ControlMode.WHEEL) {
                        SteeringWheelPad(onSteerChange = { wheelSteer = it })
                    } else {
                        ArrowSteeringPad(
                            onLeftPress = { arrowLeft = it },
                            onRightPress = { arrowRight = it }
                        )
                    }
                }

                // VIP Speedometer / Arc RPM Tachometer / Gear / Fuel / Engine Condition
                Surface(
                    color = CarbonSurface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.2.dp, VipGold.copy(alpha = 0.60f)),
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(width = 166.dp, height = 74.dp)) {
                            val rpmFrac = ((hud.rpm - 700f) / 7300f).coerceIn(0f, 1f)
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stroke = 7.dp.toPx()
                                val arcSize = Size(size.width - stroke * 2f, size.height * 1.55f)
                                val topLeft = Offset(stroke, stroke * 0.6f)
                                drawArc(
                                    color = CarbonElevated,
                                    startAngle = 185f,
                                    sweepAngle = 170f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    brush = Brush.horizontalGradient(listOf(ElectricBlue, VipGoldBright, RacingOrange, CrimsonBrake)),
                                    startAngle = 185f,
                                    sweepAngle = 170f * rpmFrac,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
                            ) {
                                Text(
                                    text = "${hud.speedKmh}",
                                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("KM/H", style = MaterialTheme.typography.labelLarge, color = ElectricBlue, fontSize = 11.sp)
                                Surface(color = VipGoldBright, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = hud.gearLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ObsidianBg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${hud.rpm.toInt()} RPM",
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 10.sp,
                            color = BrushedSilver
                        )
                        Spacer(Modifier.height(4.dp))
                        // Fuel + Engine Health bars
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.width(68.dp)) {
                                Text("FUEL ${(hud.fuel * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, fontSize = 10.sp, color = VipGoldBright)
                                LinearProgressIndicator(
                                    progress = { hud.fuel },
                                    color = VipGoldBright,
                                    trackColor = CarbonElevated,
                                    modifier = Modifier.height(5.dp)
                                )
                            }
                            Column(modifier = Modifier.width(68.dp)) {
                                Text("ENG ${(hud.engineHealth * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, fontSize = 10.sp, color = EmeraldGo)
                                LinearProgressIndicator(
                                    progress = { hud.engineHealth },
                                    color = if (hud.engineHealth > 0.4f) EmeraldGo else CrimsonBrake,
                                    trackColor = CarbonElevated,
                                    modifier = Modifier.height(5.dp)
                                )
                            }
                        }
                        if (hud.absActive || hud.tcsActive) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = listOfNotNull(if (hud.absActive) "ABS" else null, if (hud.tcsActive) "TCS" else null).joinToString(" • "),
                                style = MaterialTheme.typography.labelLarge,
                                fontSize = 10.sp,
                                color = RacingOrange
                            )
                        }
                    }
                }

                DrivingPedalsCluster(
                    isManual = transmissionMode == TransmissionMode.MANUAL,
                    isReverse = touchReverse,
                    onThrottle = { touchThrottle = it },
                    onBrake = { touchBrake = it },
                    onHandbrake = { touchHandbrake = it },
                    onToggleReverse = { touchReverse = !touchReverse },
                    onShiftUp = { renderer.shiftUp() },
                    onShiftDown = { renderer.shiftDown() }
                )
            }
        }

        // Mission Complete Dialog
        missionRewardShown?.let { (elapsed, stars, reward) ->
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xAA070B12)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CarbonSurface),
                    border = BorderStroke(1.5.dp, VipGoldBright),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.padding(24.dp).width(340.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("MISSION COMPLETE!", style = MaterialTheme.typography.headlineMedium, color = VipGoldBright)
                        Spacer(Modifier.height(6.dp))
                        Text("Time: ${String.format("%.1fs", elapsed)}  •  $stars / 3 Stars", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                        Text("Reward: +$reward CR", style = MaterialTheme.typography.titleMedium, color = EmeraldGo)
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                val (dmg, fuel, odo) = renderer.currentTelemetry()
                                onExitToMenu(dmg, fuel, odo, (hud.driftScore / 10L))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VipGoldBright, contentColor = ObsidianBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("CONTINUE TO MENU")
                        }
                    }
                }
            }
        }

        // Pause Overlay
        if (isPaused) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xBB070B12)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CarbonSurface),
                    border = BorderStroke(1.dp, CarbonBorder),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.padding(24.dp).width(320.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("PAUSED", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        Button(
                            onClick = { isPaused = false },
                            colors = ButtonDefaults.buttonColors(containerColor = RacingOrange, contentColor = ObsidianBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("RESUME DRIVING")
                        }
                        OutlinedButton(
                            onClick = {
                                renderer.refuelAndRepairInstant()
                                isPaused = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("EMERGENCY ROADSIDE REPAIR & FUEL", color = EmeraldGo)
                        }
                        OutlinedButton(
                            onClick = {
                                val (dmg, fuel, odo) = renderer.currentTelemetry()
                                onExitToMenu(dmg, fuel, odo, (hud.driftScore / 10L) + 150L)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("SAVE & EXIT TO MENU", color = CrimsonBrake)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickChip(label: String, active: Boolean = false, onClick: () -> Unit) {
    Surface(
        color = if (active) VipGoldBright else CarbonSurface.copy(alpha = 0.86f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (active) VipGold else CarbonBorder),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 11.sp,
            color = if (active) ObsidianBg else BrushedSilver,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}
