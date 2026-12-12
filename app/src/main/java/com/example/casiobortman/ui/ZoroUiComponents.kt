package com.example.casiobortman.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.casiobortman.ui.theme.KatanaGoldBorder
import com.example.casiobortman.ui.theme.ZoroFrostedCard
import com.example.casiobortman.ui.theme.ZoroFrostedSurfaceInner

/**
 * Crisp dark drop shadow for text floating directly over the bright Zoro background artwork.
 */
val ZoroFloatingTextShadow = Shadow(
    color = Color(0xD905080F),
    offset = Offset(0f, 1.5f),
    blurRadius = 6f
)

/**
 * Translucent true-glass dark card (~60% alpha) with a crisp 1.dp antique katana-gold border so
 * Roronoa Zoro's silhouette, katanas, and frame visibly shine through while metrics stay razor-sharp.
 */
@Composable
fun ZoroGlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = KatanaGoldBorder,
    containerColor: Color = ZoroFrostedCard,
    cornerRadius: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun ZoroInnerPanel(
    modifier: Modifier = Modifier,
    containerColor: Color = ZoroFrostedSurfaceInner,
    borderColor: Color = Color(0x38E5B84B),
    cornerRadius: Dp = 12.dp,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        content = content
    )
}

/**
 * Minimal vector eye icon for toggling unobstructed full-wallpaper Art Preview mode.
 */
@Composable
fun ZoroEyeIcon(
    isWallpaperOnly: Boolean,
    tint: Color,
    modifier: Modifier = Modifier.size(16.dp)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

        val eyeOutline = Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            cubicTo(w * 0.28f, h * 0.16f, w * 0.72f, h * 0.16f, w * 0.92f, h * 0.50f)
            cubicTo(w * 0.72f, h * 0.84f, w * 0.28f, h * 0.84f, w * 0.08f, h * 0.50f)
            close()
        }
        drawPath(eyeOutline, color = tint, style = stroke)

        drawCircle(
            color = tint,
            radius = minOf(w, h) * 0.16f,
            center = Offset(w * 0.50f, h * 0.50f),
            style = if (isWallpaperOnly) Stroke(width = 1.6.dp.toPx()) else stroke
        )

        if (isWallpaperOnly) {
            drawLine(
                color = tint,
                start = Offset(w * 0.18f, h * 0.84f),
                end = Offset(w * 0.82f, h * 0.16f),
                strokeWidth = 1.7.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun ZoroTabNavIcon(
    tab: CasioMainTab,
    tint: Color,
    modifier: Modifier = Modifier.size(22.dp)
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 1.9.dp.toPx()
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height

        when (tab) {
            CasioMainTab.DASHBOARD -> {
                // Activity bars + pulse line
                val barW = w * 0.16f
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.12f, h * 0.56f),
                    size = Size(barW, h * 0.34f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.42f, h * 0.30f),
                    size = Size(barW, h * 0.60f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.72f, h * 0.44f),
                    size = Size(barW, h * 0.46f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                val pulse = Path().apply {
                    moveTo(w * 0.08f, h * 0.24f)
                    lineTo(w * 0.34f, h * 0.24f)
                    lineTo(w * 0.48f, h * 0.08f)
                    lineTo(w * 0.62f, h * 0.32f)
                    lineTo(w * 0.74f, h * 0.20f)
                    lineTo(w * 0.92f, h * 0.20f)
                }
                drawPath(pulse, color = tint, style = stroke)
            }

            CasioMainTab.WATCH -> {
                // Iconic G-SHOCK DW-H5600 octagonal square watch silhouette
                // Top & bottom strap lugs
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.32f, h * 0.05f),
                    size = Size(w * 0.36f, h * 0.16f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = stroke
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.32f, h * 0.79f),
                    size = Size(w * 0.36f, h * 0.16f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = stroke
                )
                // Octagonal watch bezel
                val bezel = Path().apply {
                    moveTo(w * 0.26f, h * 0.21f)
                    lineTo(w * 0.74f, h * 0.21f)
                    lineTo(w * 0.86f, h * 0.33f)
                    lineTo(w * 0.86f, h * 0.67f)
                    lineTo(w * 0.74f, h * 0.79f)
                    lineTo(w * 0.26f, h * 0.79f)
                    lineTo(w * 0.14f, h * 0.67f)
                    lineTo(w * 0.14f, h * 0.33f)
                    close()
                }
                drawPath(bezel, color = tint, style = stroke)
                // Inner MIP screen frame
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.30f, h * 0.36f),
                    size = Size(w * 0.40f, h * 0.28f),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }

            CasioMainTab.PAGER -> {
                // Message/Pager notification card with wave dot
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.10f, h * 0.18f),
                    size = Size(w * 0.80f, h * 0.56f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = stroke
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.26f, h * 0.40f),
                    end = Offset(w * 0.74f, h * 0.40f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.26f, h * 0.56f),
                    end = Offset(w * 0.56f, h * 0.56f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                val tail = Path().apply {
                    moveTo(w * 0.28f, h * 0.74f)
                    lineTo(w * 0.22f, h * 0.90f)
                    lineTo(w * 0.44f, h * 0.74f)
                }
                drawPath(tail, color = tint, style = stroke)
            }

            CasioMainTab.SYNC -> {
                // Dual circular sync arrows
                val inset = w * 0.14f
                val arcSize = Size(w - inset * 2f, h - inset * 2f)
                drawArc(
                    color = tint,
                    startAngle = -150f,
                    sweepAngle = 135f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = stroke
                )
                drawArc(
                    color = tint,
                    startAngle = 30f,
                    sweepAngle = 135f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = stroke
                )
                // Top-right arrow head
                val topArrow = Path().apply {
                    moveTo(w * 0.72f, h * 0.22f)
                    lineTo(w * 0.86f, h * 0.34f)
                    lineTo(w * 0.88f, h * 0.16f)
                }
                drawPath(topArrow, color = tint, style = stroke)
                // Bottom-left arrow head
                val bottomArrow = Path().apply {
                    moveTo(w * 0.28f, h * 0.78f)
                    lineTo(w * 0.14f, h * 0.66f)
                    lineTo(w * 0.12f, h * 0.84f)
                }
                drawPath(bottomArrow, color = tint, style = stroke)
            }
        }
    }
}
