package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.engine.render.HudSnapshot
import com.example.engine.world.OpenWorldMap
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.EmeraldGo
import com.example.ui.theme.RacingOrange
import com.example.ui.theme.TelemetryCyan

@Composable
fun MinimapWidget(
    hud: HudSnapshot,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(116.dp)
            .clip(CircleShape)
            .background(CarbonSurface.copy(alpha = 0.85f))
            .border(2.dp, CarbonBorder, CircleShape)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val scale = 0.24f // 1 meter -> 0.24 px (~240m radius visible)

            fun worldToMap(wx: Float, wz: Float): Offset {
                val dx = (wx - hud.playerX) * scale
                val dz = (wz - hud.playerZ) * scale
                return Offset(cx + dx, cy - dz)
            }

            // River band
            val riverTop = worldToMap(hud.playerX, OpenWorldMap.RIVER_Z_MAX).y
            val riverBot = worldToMap(hud.playerX, OpenWorldMap.RIVER_Z_MIN).y
            drawRect(
                color = Color(0xFF0E4A78),
                topLeft = Offset(0f, minOf(riverTop, riverBot)),
                size = androidx.compose.ui.geometry.Size(size.width, kotlin.math.abs(riverBot - riverTop))
            )

            // N-S Roads
            for (rx in OpenWorldMap.nsRoadXs + listOf(OpenWorldMap.HIGHWAY_WEST_X, OpenWorldMap.HIGHWAY_EAST_X)) {
                val xScreen = worldToMap(rx, hud.playerZ).x
                drawLine(Color(0xFF3A485E), Offset(xScreen, 0f), Offset(xScreen, size.height), strokeWidth = 3.5f)
            }
            // E-W Roads
            for (rz in OpenWorldMap.ewRoadZs + listOf(OpenWorldMap.HIGHWAY_NORTH_Z, OpenWorldMap.HIGHWAY_SOUTH_Z)) {
                val yScreen = worldToMap(hud.playerX, rz).y
                drawLine(Color(0xFF3A485E), Offset(0f, yScreen), Offset(size.width, yScreen), strokeWidth = 3.5f)
            }

            // Petrol Stations (Emerald squares)
            for (zone in OpenWorldMap.serviceZones) {
                val p = worldToMap(zone.x, zone.z)
                drawCircle(
                    color = if (zone.isPetrolStation) EmeraldGo else TelemetryCyan,
                    radius = 4.5f,
                    center = p
                )
            }

            // Traffic blips
            for (blip in hud.trafficBlips) {
                val p = worldToMap(blip.x, blip.z)
                drawCircle(Color(0xFFCBD5E1), radius = 2.6f, center = p)
            }

            // Active Mission Target
            if (hud.nextCheckpointX != null && hud.nextCheckpointZ != null) {
                val tp = worldToMap(hud.nextCheckpointX, hud.nextCheckpointZ)
                drawCircle(RacingOrange, radius = 6.5f, center = tp)
            }

            // Player directional chevron at center
            val deg = Math.toDegrees(hud.playerYawRad.toDouble()).toFloat()
            rotate(degrees = deg, pivot = Offset(cx, cy)) {
                val arrow = Path().apply {
                    moveTo(cx, cy - 10f)
                    lineTo(cx + 7f, cy + 8f)
                    lineTo(cx, cy + 4f)
                    lineTo(cx - 7f, cy + 8f)
                    close()
                }
                drawPath(arrow, color = RacingOrange)
            }
        }
        Text(
            text = "N",
            style = MaterialTheme.typography.labelLarge,
            color = TelemetryCyan,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 3.dp)
        )
    }
}
