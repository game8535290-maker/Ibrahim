package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonBrake
import com.example.ui.theme.EmeraldGo
import com.example.ui.theme.RacingOrange
import com.example.ui.theme.TelemetryCyan
import kotlin.math.atan2

@Composable
fun SteeringWheelPad(
    onSteerChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var wheelAngleDeg by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(144.dp)
            .clip(CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        wheelAngleDeg = 0f
                        onSteerChange(0f)
                    },
                    onDragCancel = {
                        wheelAngleDeg = 0f
                        onSteerChange(0f)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.5f
                        val dx = change.position.x - cx
                        val dy = change.position.y - cy
                        val rawDeg = Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat()
                        val clamped = rawDeg.coerceIn(-90f, 90f)
                        wheelAngleDeg = clamped
                        onSteerChange((clamped / 90f).coerceIn(-1f, 1f))
                    }
                )
            }
            .testTag("steering_wheel_control"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val r = size.minDimension * 0.44f
            val c = Offset(size.width * 0.5f, size.height * 0.5f)
            rotate(degrees = wheelAngleDeg, pivot = c) {
                drawCircle(color = Color(0xCC111827), radius = r, center = c)
                drawCircle(color = Color(0xFFCBD5E1), radius = r, center = c, style = Stroke(width = 16f))
                // Top center orange motorsport marker
                drawLine(
                    color = RacingOrange,
                    start = Offset(c.x, c.y - r - 6f),
                    end = Offset(c.x, c.y - r + 10f),
                    strokeWidth = 10f,
                    cap = StrokeCap.Round
                )
                // Spokes
                drawLine(Color(0xFF64748B), Offset(c.x - r + 8f, c.y), Offset(c.x + r - 8f, c.y), strokeWidth = 12f)
                drawLine(Color(0xFF64748B), Offset(c.x, c.y), Offset(c.x, c.y + r - 8f), strokeWidth = 12f)
                drawCircle(color = RacingOrange, radius = 16f, center = c)
            }
        }
    }
}

@Composable
fun ArrowSteeringPad(
    onLeftPress: (Boolean) -> Unit,
    onRightPress: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HoldTouchButton(
            onPressedChange = onLeftPress,
            color = CarbonElevated,
            modifier = Modifier.size(68.dp).testTag("steer_left_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Steer Left", tint = Color.White, modifier = Modifier.size(38.dp))
        }
        HoldTouchButton(
            onPressedChange = onRightPress,
            color = CarbonElevated,
            modifier = Modifier.size(68.dp).testTag("steer_right_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Steer Right", tint = Color.White, modifier = Modifier.size(38.dp))
        }
    }
}

@Composable
fun HoldTouchButton(
    onPressedChange: (Boolean) -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        color = color.copy(alpha = 0.88f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, CarbonBorder),
        modifier = modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    when (event.type) {
                        PointerEventType.Press -> onPressedChange(true)
                        PointerEventType.Release, PointerEventType.Exit -> onPressedChange(false)
                    }
                }
            }
        }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}

@Composable
fun DrivingPedalsCluster(
    isManual: Boolean,
    isReverse: Boolean,
    onThrottle: (Boolean) -> Unit,
    onBrake: (Boolean) -> Unit,
    onHandbrake: (Boolean) -> Unit,
    onToggleReverse: () -> Unit,
    onShiftUp: () -> Unit,
    onShiftDown: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isManual) {
                Surface(
                    color = CarbonSurface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TelemetryCyan),
                    onClick = onShiftDown,
                    modifier = Modifier.size(width = 48.dp, height = 44.dp).testTag("gear_down_button")
                ) {
                    Box(contentAlignment = Alignment.Center) { Text("G-", style = MaterialTheme.typography.labelLarge, color = TelemetryCyan) }
                }
                Surface(
                    color = CarbonSurface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TelemetryCyan),
                    onClick = onShiftUp,
                    modifier = Modifier.size(width = 48.dp, height = 44.dp).testTag("gear_up_button")
                ) {
                    Box(contentAlignment = Alignment.Center) { Text("G+", style = MaterialTheme.typography.labelLarge, color = TelemetryCyan) }
                }
            }
            Surface(
                color = if (isReverse) RacingOrange else CarbonSurface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (isReverse) RacingOrange else CarbonBorder),
                onClick = onToggleReverse,
                modifier = Modifier.height(44.dp).testTag("reverse_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text(if (isReverse) "REV ON" else "REV", style = MaterialTheme.typography.labelLarge, color = if (isReverse) Color.Black else Color.White)
                }
            }
            HoldTouchButton(
                onPressedChange = onHandbrake,
                color = CrimsonBrake.copy(alpha = 0.72f),
                modifier = Modifier.size(width = 64.dp, height = 44.dp).testTag("handbrake_button")
            ) {
                Text("HB", style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            HoldTouchButton(
                onPressedChange = onBrake,
                color = CrimsonBrake,
                modifier = Modifier.width(72.dp).height(88.dp).testTag("brake_button")
            ) {
                Text("BRAKE", style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
            HoldTouchButton(
                onPressedChange = onThrottle,
                color = EmeraldGo,
                modifier = Modifier.width(82.dp).height(108.dp).testTag("accelerate_button")
            ) {
                Text("GAS", style = MaterialTheme.typography.labelLarge, color = Color.Black)
            }
        }
    }
}
