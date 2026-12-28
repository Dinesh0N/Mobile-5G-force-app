package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.radio.SpeedTestPhase
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.SpaceGroteskFontFamily
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

/**
 * Logarithmic normalization (0..1000 Mbps -> 0f..1f) so both 4G LTE (15-60 Mbps)
 * and 5G NR (200-900 Mbps) animate smoothly across the 240-degree speedometer arc.
 */
internal fun mbpsToGaugeFraction(mbps: Double): Float {
    if (mbps <= 0.0) return 0f
    val clamped = mbps.coerceIn(0.0, 1000.0)
    val scaled = ln(1.0 + clamped * 0.25) / ln(1.0 + 1000.0 * 0.25)
    return scaled.toFloat().coerceIn(0f, 1f)
}

@Composable
fun RadialSpeedGauge(
    currentMbps: Double,
    phase: SpeedTestPhase,
    statusNote: String,
    modifier: Modifier = Modifier
) {
    val targetFraction = when (phase) {
        SpeedTestPhase.IDLE -> 0f
        SpeedTestPhase.PING -> 0.08f
        else -> mbpsToGaugeFraction(currentMbps)
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "gauge_sweep"
    )

    val animatedReadout by animateFloatAsState(
        targetValue = currentMbps.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "gauge_number"
    )

    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val activeStartColor = when (phase) {
        SpeedTestPhase.UPLOAD -> tertiaryColor
        else -> primaryColor
    }
    val activeEndColor = when (phase) {
        SpeedTestPhase.UPLOAD -> primaryColor
        else -> secondaryColor
    }

    val phaseBadge = when (phase) {
        SpeedTestPhase.IDLE -> "READY"
        SpeedTestPhase.PING -> "PING"
        SpeedTestPhase.DOWNLOAD -> "DOWNLOAD"
        SpeedTestPhase.UPLOAD -> "UPLOAD"
        SpeedTestPhase.COMPLETE -> "COMPLETE"
        SpeedTestPhase.ERROR -> "OFFLINE"
    }

    val gaugeDesc = stringResource(R.string.cd_speed_gauge)

    Box(
        modifier = modifier
            .size(240.dp)
            .semantics { contentDescription = gaugeDesc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 16.dp.toPx()
            val inset = strokeWidth + 14.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = (size.minDimension / 2f) - 4.dp.toPx()

            val startAngle = 150f
            val totalSweep = 240f

            // Subtle ambient radial halo behind active readout
            if (animatedFraction > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeEndColor.copy(alpha = 0.14f * animatedFraction),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.minDimension * 0.48f
                    ),
                    radius = size.minDimension * 0.48f,
                    center = center
                )
            }

            // Perimeter precision tick marks (25 ticks across 240°)
            val tickCount = 24
            for (i in 0..tickCount) {
                val frac = i.toFloat() / tickCount
                val angleDeg = startAngle + frac * totalSweep
                val angleRad = angleDeg * (PI / 180.0)
                val isMajor = i % 4 == 0
                val innerR = outerRadius - if (isMajor) 10.dp.toPx() else 5.dp.toPx()
                val startPt = Offset(
                    x = center.x + (innerR * cos(angleRad)).toFloat(),
                    y = center.y + (innerR * sin(angleRad)).toFloat()
                )
                val endPt = Offset(
                    x = center.x + (outerRadius * cos(angleRad)).toFloat(),
                    y = center.y + (outerRadius * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = if (frac <= animatedFraction) activeStartColor else tickColor,
                    start = startPt,
                    end = endPt,
                    strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Background arc track
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Active glowing gradient arc
            val activeSweep = (totalSweep * animatedFraction).coerceAtLeast(
                if (phase == SpeedTestPhase.PING) 14f else 0f
            )
            if (activeSweep > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to activeEndColor,
                        0.42f to activeStartColor,
                        0.75f to activeEndColor,
                        1.0f to activeStartColor,
                        center = center
                    ),
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Glowing tip dot at end of sweep
                val tipAngleRad = (startAngle + activeSweep) * (PI / 180.0)
                val arcRadius = arcSize.width / 2f
                val tipOffset = Offset(
                    x = center.x + (arcRadius * cos(tipAngleRad)).toFloat(),
                    y = center.y + (arcRadius * sin(tipAngleRad)).toFloat()
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.9f),
                    radius = 4.dp.toPx(),
                    center = tipOffset
                )
            }
        }

        // Center digital readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Surface(
                color = activeStartColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = phaseBadge,
                    style = MonoBadgeStyle,
                    color = activeStartColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val formattedSpeed = if (animatedReadout >= 100f) {
                String.format(Locale.US, "%.0f", animatedReadout)
            } else {
                String.format(Locale.US, "%.1f", animatedReadout)
            }

            Text(
                text = formattedSpeed,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 44.sp,
                lineHeight = 48.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "Mbps",
                style = MonoBadgeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (statusNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = statusNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ThroughputWaveformChart(
    samples: List<Float>,
    isUpload: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor = if (isUpload) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val fillTopColor = lineColor.copy(alpha = 0.28f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val strokePath = remember { Path() }
    val fillPath = remember { Path() }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.speed_waveform_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val peak = samples.maxOrNull() ?: 0f
            Text(
                text = String.format(Locale.US, "Peak %.1f Mbps", peak),
                style = MonoBadgeStyle,
                color = lineColor
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
        ) {
            // Subtle horizontal reference gridlines
            for (row in 0..2) {
                val y = size.height * (row / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (samples.size < 2) return@Canvas

            val maxVal = (samples.maxOrNull() ?: 1f).coerceAtLeast(10f) * 1.15f
            val stepX = size.width / (samples.size - 1).coerceAtLeast(1)

            strokePath.reset()
            fillPath.reset()

            samples.forEachIndexed { index, value ->
                val x = index * stepX
                val y = size.height - ((value / maxVal).coerceIn(0f, 1f) * size.height)
                if (index == 0) {
                    strokePath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    strokePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }

            fillPath.lineTo(size.width, size.height)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(fillTopColor, Color.Transparent)
                )
            )

            drawPath(
                path = strokePath,
                color = lineColor,
                style = Stroke(
                    width = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            val lastX = (samples.size - 1) * stepX
            val lastY = size.height - ((samples.last() / maxVal).coerceIn(0f, 1f) * size.height)
            drawCircle(
                color = lineColor,
                radius = 4.dp.toPx(),
                center = Offset(lastX, lastY)
            )
        }
    }
}
