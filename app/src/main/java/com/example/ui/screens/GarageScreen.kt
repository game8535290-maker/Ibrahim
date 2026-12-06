package com.example.ui.screens

import android.opengl.GLSurfaceView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.OwnedCar
import com.example.data.model.UserProfile
import com.example.data.model.VehicleCatalog
import com.example.engine.math.parseHexColor
import com.example.engine.render.GarageRenderer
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
fun GarageScreen(
    profile: UserProfile,
    ownedCars: List<OwnedCar>,
    activeCar: OwnedCar,
    statusBanner: String?,
    onClearBanner: () -> Unit,
    onSelectCar: (String) -> Unit,
    onBuyCar: (com.example.data.model.VehicleSpec) -> Unit,
    onSellCar: (OwnedCar) -> Unit,
    onCustomizeCar: (OwnedCar, String, Int, Int, Int, Int, Int, String) -> Unit,
    onUpgradePart: (OwnedCar, String) -> Unit,
    onRepairAndRefuel: (OwnedCar) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var openDoors by remember { mutableStateOf(false) }
    var openHood by remember { mutableStateOf(false) }
    var openTrunk by remember { mutableStateOf(false) }

    val renderer = remember { GarageRenderer(activeCar) }
    LaunchedEffect(activeCar) {
        renderer.updateCar(activeCar)
    }
    LaunchedEffect(openDoors, openHood, openTrunk) {
        renderer.openDoors = openDoors
        renderer.openHood = openHood
        renderer.openTrunk = openTrunk
    }

    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    DisposableEffect(Unit) {
        onDispose { glViewRef?.onPause() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("garage_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to menu", tint = Color.White)
                }
                Column {
                    Text("VIP 3D SHOWROOM", style = MaterialTheme.typography.titleMedium, color = VipGoldBright)
                    Text(activeCar.spec().name, style = MaterialTheme.typography.bodyMedium, color = ElectricBlue)
                }
            }
            Surface(
                color = CarbonElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, VipGold.copy(alpha = 0.65f))
            ) {
                Text(
                    text = "${profile.credits} CR",
                    style = MaterialTheme.typography.labelLarge,
                    color = VipGoldBright,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        if (statusBanner != null) {
            Surface(
                color = TelemetryCyan.copy(alpha = 0.18f),
                modifier = Modifier.fillMaxWidth().clickable { onClearBanner() }
            ) {
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // Interactive 3D OpenGL Showroom Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        renderer.addOrbitDelta(dragAmount.x, dragAmount.y)
                    }
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(3)
                        setRenderer(renderer)
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                        glViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Articulation controls (Doors, Hood, Trunk)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TogglePill("Doors", openDoors) { openDoors = !openDoors }
                TogglePill("Hood", openHood) { openHood = !openHood }
                TogglePill("Trunk", openTrunk) { openTrunk = !openTrunk }
                TogglePill("Auto Spin", renderer.autoRotate) { renderer.autoRotate = !renderer.autoRotate }
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = CarbonSurface,
            contentColor = VipGoldBright
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("VEHICLES") },
                icon = { Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("VISUALS") },
                icon = { Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("UPGRADES") },
                icon = { Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }

        when (selectedTab) {
            0 -> VehiclesTab(profile, ownedCars, activeCar, onSelectCar, onBuyCar, onSellCar, onRepairAndRefuel)
            1 -> VisualsTab(activeCar, onCustomizeCar)
            else -> UpgradesTab(activeCar, onUpgradePart)
        }
    }
}

@Composable
private fun TogglePill(label: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (active) VipGold else CarbonSurface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, if (active) VipGoldBright else CarbonBorder),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) ObsidianBg else BrushedSilver,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun VehiclesTab(
    profile: UserProfile,
    ownedCars: List<OwnedCar>,
    activeCar: OwnedCar,
    onSelectCar: (String) -> Unit,
    onBuyCar: (com.example.data.model.VehicleSpec) -> Unit,
    onSellCar: (OwnedCar) -> Unit,
    onRepairAndRefuel: (OwnedCar) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (activeCar.damage > 0.03 || activeCar.fuel < 0.95) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CarbonElevated),
                    border = BorderStroke(1.dp, CrimsonBrake.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vehicle Service Needed", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(
                                "Damage: ${(activeCar.damage * 100).toInt()}% • Fuel: ${(activeCar.fuel * 100).toInt()}%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onRepairAndRefuel(activeCar) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldGo, contentColor = ObsidianBg)
                        ) {
                            Text("REPAIR & FUEL")
                        }
                    }
                }
            }
        }

        items(VehicleCatalog.all) { spec ->
            val owned = ownedCars.firstOrNull { it.modelId == spec.modelId }
            val isSelected = owned?.id == activeCar.id
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) CarbonElevated else CarbonSurface
                ),
                border = BorderStroke(1.dp, if (isSelected) RacingOrange else CarbonBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(spec.category.label.uppercase(), style = MaterialTheme.typography.labelLarge, color = TelemetryCyan)
                            Text(spec.name, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        }
                        if (owned != null) {
                            Surface(color = EmeraldGo.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    if (isSelected) "SELECTED" else "OWNED",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldGo,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        } else {
                            Text("${spec.price} CR", style = MaterialTheme.typography.labelLarge, color = RacingOrange)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(spec.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${spec.maxHorsepower.toInt()} HP • ${spec.topSpeedKmh.toInt()} KM/H • ${spec.drivetrain.name}",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (owned != null) {
                                if (!isSelected) {
                                    Button(
                                        onClick = { onSelectCar(owned.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = RacingOrange, contentColor = ObsidianBg)
                                    ) {
                                        Text("DRIVE")
                                    }
                                }
                                if (ownedCars.size > 1) {
                                    OutlinedButton(onClick = { onSellCar(owned) }) {
                                        Text("SELL", color = CrimsonBrake)
                                    }
                                }
                            } else {
                                Button(
                                    onClick = { onBuyCar(spec) },
                                    enabled = profile.credits >= spec.price,
                                    colors = ButtonDefaults.buttonColors(containerColor = TelemetryCyan, contentColor = ObsidianBg)
                                ) {
                                    Text("BUY")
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
private fun VisualsTab(
    activeCar: OwnedCar,
    onCustomizeCar: (OwnedCar, String, Int, Int, Int, Int, Int, String) -> Unit
) {
    val swatches = listOf(
        "#D4AF37", "#0EA5E9", "#E11D48", "#F97316", "#FACC15",
        "#10B981", "#7C3AED", "#F8FAFC", "#1E293B", "#0B0E14"
    )
    val rimNames = listOf("Machined Alloy", "Obsidian Matte", "Motorsport Gold", "Crimson Track", "Cyan Electric")
    val spoilerNames = listOf("None", "Carbon Lip", "GT Wing", "Swan-Neck Track")
    val kitNames = listOf("Stock", "Aero Splitter", "Widebody GT")
    val interiorNames = listOf("Obsidian", "Saddle Tan", "Crimson", "Ivory Cream")
    val tintNames = listOf("Clear", "Smoke 35%", "Limo Dark", "VIP Gold Mirror")
    val neonOptions = listOf(
        "NONE" to "Off",
        "#38BDF8" to "Electric",
        "#D4AF37" to "VIP Gold",
        "#F97316" to "Orange",
        "#E11D48" to "Crimson",
        "#10B981" to "Emerald",
        "#A855F7" to "Ultraviolet"
    )

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text("METALLIC BODY PAINT", style = MaterialTheme.typography.labelLarge, color = VipGoldBright)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(swatches) { hex ->
                    val rgb = parseHexColor(hex)
                    val selected = activeCar.paintColor.equals(hex, ignoreCase = true)
                    Surface(
                        shape = CircleShape,
                        color = Color(rgb[0], rgb[1], rgb[2]),
                        border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) VipGoldBright else CarbonBorder),
                        modifier = Modifier
                            .size(46.dp)
                            .clickable {
                                onCustomizeCar(
                                    activeCar, hex, activeCar.rimStyle, activeCar.spoilerStyle,
                                    activeCar.bodyKit, activeCar.interiorTrim, activeCar.windowTint, activeCar.neonColor
                                )
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = "Selected paint", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("NEON UNDERGLOW", style = MaterialTheme.typography.labelLarge, color = ElectricBlue)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(neonOptions) { (hex, label) ->
                    val selected = activeCar.neonColor.equals(hex, ignoreCase = true)
                    val bgColor = if (hex == "NONE") CarbonElevated else {
                        val rgb = parseHexColor(hex)
                        Color(rgb[0], rgb[1], rgb[2])
                    }
                    Surface(
                        color = bgColor,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) VipGoldBright else CarbonBorder),
                        modifier = Modifier
                            .height(44.dp)
                            .clickable {
                                onCustomizeCar(
                                    activeCar, activeCar.paintColor, activeCar.rimStyle, activeCar.spoilerStyle,
                                    activeCar.bodyKit, activeCar.interiorTrim, activeCar.windowTint, hex
                                )
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (hex == "NONE" || hex == "#E11D48") Color.White else ObsidianBg
                            )
                        }
                    }
                }
            }
        }

        item {
            SelectorRow("WINDOW TINT", tintNames, activeCar.windowTint) { idx ->
                onCustomizeCar(
                    activeCar, activeCar.paintColor, activeCar.rimStyle, activeCar.spoilerStyle,
                    activeCar.bodyKit, activeCar.interiorTrim, idx, activeCar.neonColor
                )
            }
        }
        item {
            SelectorRow("WHEELS & RIMS", rimNames, activeCar.rimStyle) { idx ->
                onCustomizeCar(
                    activeCar, activeCar.paintColor, idx, activeCar.spoilerStyle,
                    activeCar.bodyKit, activeCar.interiorTrim, activeCar.windowTint, activeCar.neonColor
                )
            }
        }
        item {
            SelectorRow("REAR SPOILER", spoilerNames, activeCar.spoilerStyle) { idx ->
                onCustomizeCar(
                    activeCar, activeCar.paintColor, activeCar.rimStyle, idx,
                    activeCar.bodyKit, activeCar.interiorTrim, activeCar.windowTint, activeCar.neonColor
                )
            }
        }
        item {
            SelectorRow("BODY KIT", kitNames, activeCar.bodyKit) { idx ->
                onCustomizeCar(
                    activeCar, activeCar.paintColor, activeCar.rimStyle, activeCar.spoilerStyle,
                    idx, activeCar.interiorTrim, activeCar.windowTint, activeCar.neonColor
                )
            }
        }
        item {
            SelectorRow("INTERIOR TRIM", interiorNames, activeCar.interiorTrim) { idx ->
                onCustomizeCar(
                    activeCar, activeCar.paintColor, activeCar.rimStyle, activeCar.spoilerStyle,
                    activeCar.bodyKit, idx, activeCar.windowTint, activeCar.neonColor
                )
            }
        }
    }
}

@Composable
private fun SelectorRow(title: String, options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge, color = VipGoldBright)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(options.size) { idx ->
                val active = idx == selectedIndex
                Surface(
                    color = if (active) VipGold else CarbonElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (active) VipGoldBright else CarbonBorder),
                    modifier = Modifier.clickable { onSelect(idx) }
                ) {
                    Text(
                        text = options[idx],
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (active) ObsidianBg else Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun UpgradesTab(
    activeCar: OwnedCar,
    onUpgradePart: (OwnedCar, String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            UpgradeCard(
                title = "Engine & Turbo ECU",
                subtitle = "+14% Horsepower & Top Speed per level",
                level = activeCar.engineLevel,
                onUpgrade = { onUpgradePart(activeCar, "engine") }
            )
        }
        item {
            UpgradeCard(
                title = "Carbon-Ceramic Brakes",
                subtitle = "+14% Stopping Force & ABS modulation",
                level = activeCar.brakesLevel,
                onUpgrade = { onUpgradePart(activeCar, "brakes") }
            )
        }
        item {
            UpgradeCard(
                title = "Coilover Suspension",
                subtitle = "+10% Cornering Grip & Body Control",
                level = activeCar.suspensionLevel,
                onUpgrade = { onUpgradePart(activeCar, "suspension") }
            )
        }
    }
}

@Composable
private fun UpgradeCard(title: String, subtitle: String, level: Int, onUpgrade: () -> Unit) {
    val cost = level * 2500L
    Card(
        colors = CardDefaults.cardColors(containerColor = CarbonElevated),
        border = BorderStroke(1.dp, CarbonBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Text("Level $level / 5", style = MaterialTheme.typography.labelLarge, color = TelemetryCyan)
            }
            Button(
                onClick = onUpgrade,
                enabled = level < 5,
                colors = ButtonDefaults.buttonColors(containerColor = RacingOrange, contentColor = ObsidianBg)
            ) {
                Text(if (level >= 5) "MAXED" else "UPGRADE ($cost CR)")
            }
        }
    }
}
