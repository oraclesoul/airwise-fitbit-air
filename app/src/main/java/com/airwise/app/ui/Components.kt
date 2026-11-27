package com.airwise.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airwise.app.data.SleepSegment

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth().clip(shape).let { if (onClick != null) it.clickable(onClick = onClick) else it },
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(start = 4.dp, top = 8.dp),
    )
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f)) }
}

@Composable
fun RingGauge(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    stroke: Dp = 12.dp,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val arcSize = Size(size.width - s, size.height - s)
            val topLeft = Offset(s / 2, s / 2)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(s))
            if (progress > 0f) {
                drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, arcSize, style = Stroke(s, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

@Composable
fun ScoreRing(label: String, score: Int?, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        RingGauge((score ?: 0) / 100f, color, Modifier.size(84.dp), stroke = 9.dp) {
            Text(score?.toString() ?: "–", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BarChart(
    values: List<Float>,
    labels: List<String>,
    color: Color,
    modifier: Modifier = Modifier,
    goal: Float? = null,
    chartHeight: Dp = 120.dp,
) {
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dim = color.copy(alpha = 0.45f)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(chartHeight)) {
            val max = maxOf(values.maxOrNull() ?: 0f, goal ?: 0f, 1f) * 1.1f
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val barW = slot * 0.62f
            values.forEachIndexed { i, v ->
                val h = size.height * (v / max)
                drawRoundRect(
                    color = if (i == values.lastIndex) color else dim,
                    topLeft = Offset(i * slot + (slot - barW) / 2, size.height - h),
                    size = Size(barW, h.coerceAtLeast(if (v > 0) 3f else 0f)),
                    cornerRadius = CornerRadius(barW / 3, barW / 3),
                )
            }
            if (goal != null) {
                val y = size.height * (1 - goal / max)
                drawLine(
                    goalColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            labels.forEach {
                Text(
                    it, Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Line chart that skips missing (null) values; x positions are the list indices unless [xs] is given. */
@Composable
fun LineChart(
    ys: List<Float?>,
    color: Color,
    modifier: Modifier = Modifier,
    xs: List<Float>? = null,
    xRange: ClosedFloatingPointRange<Float>? = null,
    baseline: Float? = null,
    fill: Boolean = true,
) {
    val baseColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val pts = ys.mapIndexedNotNull { i, y -> y?.let { (xs?.get(i) ?: i.toFloat()) to it } }
        if (pts.size < 2) {
            drawLine(baseColor, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 2f)
            pts.firstOrNull()?.let { drawCircle(color, 5f, Offset(size.width / 2, size.height / 2)) }
            return@Canvas
        }
        val xMin = xRange?.start ?: pts.minOf { it.first }
        val xMax = xRange?.endInclusive ?: pts.maxOf { it.first }
        var yMin = pts.minOf { it.second }
        var yMax = pts.maxOf { it.second }
        baseline?.let { yMin = minOf(yMin, it); yMax = maxOf(yMax, it) }
        if (yMax - yMin < 1e-3f) { yMax += 1f; yMin -= 1f }
        val pad = (yMax - yMin) * 0.15f
        yMin -= pad; yMax += pad
        fun px(x: Float) = (x - xMin) / (xMax - xMin).coerceAtLeast(1e-3f) * size.width
        fun py(y: Float) = size.height - (y - yMin) / (yMax - yMin) * size.height

        baseline?.let {
            drawLine(
                baseColor, Offset(0f, py(it)), Offset(size.width, py(it)), strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        }
        val path = Path()
        pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(px(p.first), py(p.second)) else path.lineTo(px(p.first), py(p.second)) }
        if (fill) {
            val area = Path().apply {
                addPath(path)
                lineTo(px(pts.last().first), size.height)
                lineTo(px(pts.first().first), size.height)
                close()
            }
            drawPath(area, color.copy(alpha = 0.12f))
        }
        drawPath(path, color, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        pts.last().let { drawCircle(color, 7f, Offset(px(it.first), py(it.second))) }
    }
}

@Composable
fun Hypnogram(segments: List<SleepSegment>, startMs: Long, endMs: Long, modifier: Modifier = Modifier) {
    val colors = mapOf(
        SleepSegment.AWAKE to Brand.Awake, SleepSegment.REM to Brand.Rem,
        SleepSegment.LIGHT to Brand.Light, SleepSegment.DEEP to Brand.Deep,
    )
    // Top to bottom: awake, REM, light, deep
    val rowOf = mapOf(SleepSegment.AWAKE to 0, SleepSegment.REM to 1, SleepSegment.LIGHT to 2, SleepSegment.DEEP to 3)
    Canvas(modifier) {
        val total = (endMs - startMs).coerceAtLeast(1).toFloat()
        val rowH = size.height / 4
        segments.forEach { s ->
            val x = (s.startMs - startMs) / total * size.width
            val w = ((s.endMs - s.startMs) / total * size.width).coerceAtLeast(2f)
            val row = rowOf[s.stage] ?: 2
            drawRoundRect(
                colors[s.stage] ?: Brand.Light,
                topLeft = Offset(x, row * rowH + rowH * 0.12f),
                size = Size(w, rowH * 0.76f),
                cornerRadius = CornerRadius(6f, 6f),
            )
        }
    }
}

@Composable
fun StatTile(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier,
    sub: String? = null,
    onClick: (() -> Unit)? = null,
) {
    AppCard(modifier, onClick) {
        IconBadge(icon, tint, 36.dp)
        Spacer(Modifier.height(10.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = tint) }
    }
}

@Composable
fun KeyValueRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
