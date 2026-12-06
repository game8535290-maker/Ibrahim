package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ControlMode
import com.example.data.model.GraphicsQuality
import com.example.data.model.TransmissionMode
import com.example.data.model.UserProfile
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonBrake
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RacingOrange
import com.example.ui.theme.TelemetryCyan

@Composable
fun SettingsScreen(
    profile: UserProfile,
    onSaveSettings: (
        GraphicsQuality, Double, Double, Double, ControlMode, TransmissionMode, Boolean, Boolean
    ) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    var quality by remember(profile.graphicsQuality) { mutableStateOf(GraphicsQuality.fromRaw(profile.graphicsQuality)) }
    var masterVol by remember(profile.masterVolume) { mutableDoubleStateOf(profile.masterVolume) }
    var musicVol by remember(profile.musicVolume) { mutableDoubleStateOf(profile.musicVolume) }
    var sfxVol by remember(profile.sfxVolume) { mutableDoubleStateOf(profile.sfxVolume) }
    var controlMode by remember(profile.controlMode) { mutableStateOf(ControlMode.fromRaw(profile.controlMode)) }
    var transmission by remember(profile.transmissionMode) { mutableStateOf(TransmissionMode.fromRaw(profile.transmissionMode)) }
    var absEnabled by remember(profile.absEnabled) { mutableStateOf(profile.absEnabled) }
    var tcsEnabled by remember(profile.tcsEnabled) { mutableStateOf(profile.tcsEnabled) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text("SIMULATOR SETTINGS", style = MaterialTheme.typography.headlineMedium, color = Color.White)
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
        ) {
            item {
                SettingsCard("GRAPHICS QUALITY") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        GraphicsQuality.entries.forEach { q ->
                            val active = q == quality
                            Surface(
                                color = if (active) RacingOrange else CarbonSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (active) RacingOrange else CarbonBorder),
                                modifier = Modifier.weight(1f).clickable { quality = q }
                            ) {
                                Text(
                                    q.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) ObsidianBg else Color.White,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsCard("AUDIO & SOUND EFFECTS") {
                    VolumeSlider("Master Volume", masterVol) { masterVol = it }
                    VolumeSlider("Engine & World SFX", sfxVol) { sfxVol = it }
                    VolumeSlider("Ambient Cruise Music", musicVol) { musicVol = it }
                }
            }

            item {
                SettingsCard("DRIVING CONTROLS & ASSISTS") {
                    Text("Mobile Steering Style", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ControlMode.entries.forEach { cm ->
                            val active = cm == controlMode
                            Surface(
                                color = if (active) TelemetryCyan else CarbonSurface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).clickable { controlMode = cm }
                            ) {
                                Text(
                                    cm.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (active) ObsidianBg else Color.White,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Transmission", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TransmissionMode.entries.forEach { tm ->
                            val active = tm == transmission
                            Surface(
                                color = if (active) TelemetryCyan else CarbonSurface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).clickable { transmission = tm }
                            ) {
                                Text(
                                    tm.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (active) ObsidianBg else Color.White,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    ToggleRow("ABS (Anti-Lock Braking)", absEnabled) { absEnabled = it }
                    ToggleRow("TCS (Traction Control)", tcsEnabled) { tcsEnabled = it }
                }
            }

            item {
                Button(
                    onClick = {
                        onSaveSettings(quality, masterVol, musicVol, sfxVol, controlMode, transmission, absEnabled, tcsEnabled)
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RacingOrange, contentColor = ObsidianBg),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("settings_save_button")
                ) {
                    Text("SAVE & APPLY SETTINGS", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    border = BorderStroke(1.dp, CrimsonBrake),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button")
                ) {
                    Text("SIGN OUT GOOGLE ACCOUNT", style = MaterialTheme.typography.labelLarge, color = CrimsonBrake)
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CarbonElevated),
        border = BorderStroke(1.dp, CarbonBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = TelemetryCyan)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun VolumeSlider(label: String, value: Double, onChange: (Double) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = RacingOrange)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toDouble()) },
            colors = SliderDefaults.colors(thumbColor = RacingOrange, activeTrackColor = RacingOrange)
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Color.White)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
