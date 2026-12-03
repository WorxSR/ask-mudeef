package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldLightGlow
import com.example.ui.theme.EmeraldPrimary

/**
 * Shared botanical herb logo (🌿) used across Splash, Welcome, Header, and FAB.
 * Uses the bundled glossy 3D herb asset for full-color surfaces and switches to
 * a crisp monochrome silhouette when tinted (e.g. white on the Emerald FAB).
 */
@Composable
fun MudeefBranchLogo(
    modifier: Modifier = Modifier,
    monochromeColor: Color? = null,
    contentDescription: String? = null,
    stemColor: Color = EmeraldDeep,
    darkLeafColor: Color = EmeraldDeep,
    midLeafColor: Color = EmeraldPrimary,
    brightLeafColor: Color = EmeraldBright,
    veinColor: Color = EmeraldLightGlow,
) {
    if (monochromeColor == null) {
        Image(
            painter = painterResource(id = R.drawable.mudeef_herb_logo),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
        return
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val resolvedStem = monochromeColor
        val resolvedDarkLeaf = monochromeColor
        val resolvedMidLeaf = monochromeColor
        val resolvedBrightLeaf = monochromeColor
        val resolvedVein = monochromeColor.copy(alpha = 0.45f)

        val stemPath = Path().apply {
            moveTo(w * 0.17f, h * 0.85f)
            quadraticTo(w * 0.44f, h * 0.56f, w * 0.75f, h * 0.24f)
        }
        drawPath(
            path = stemPath,
            color = resolvedStem,
            style = Stroke(width = w * 0.056f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        fun drawLeaf(
            baseX: Float,
            baseY: Float,
            tipX: Float,
            tipY: Float,
            spread: Float,
            fill: Color,
        ) {
            val bx = w * baseX
            val by = h * baseY
            val tx = w * tipX
            val ty = h * tipY
            val dx = tx - bx
            val dy = ty - by
            val len = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val wing = w * spread

            val leafPath = Path().apply {
                moveTo(bx, by)
                cubicTo(
                    bx + dx * 0.28f + nx * wing,
                    by + dy * 0.28f + ny * wing,
                    bx + dx * 0.72f + nx * (wing * 0.72f),
                    by + dy * 0.72f + ny * (wing * 0.72f),
                    tx,
                    ty,
                )
                cubicTo(
                    bx + dx * 0.72f - nx * (wing * 0.72f),
                    by + dy * 0.72f - ny * (wing * 0.72f),
                    bx + dx * 0.28f - nx * wing,
                    by + dy * 0.28f - ny * wing,
                    bx,
                    by,
                )
                close()
            }
            drawPath(path = leafPath, color = fill)

            drawLine(
                color = resolvedVein,
                start = Offset(bx + dx * 0.10f, by + dy * 0.10f),
                end = Offset(bx + dx * 0.78f, by + dy * 0.78f),
                strokeWidth = (w * 0.014f).coerceAtLeast(1f),
                cap = StrokeCap.Round,
            )
        }

        drawLeaf(baseX = 0.28f, baseY = 0.72f, tipX = 0.11f, tipY = 0.45f, spread = 0.10f, fill = resolvedDarkLeaf)
        drawLeaf(baseX = 0.30f, baseY = 0.71f, tipX = 0.61f, tipY = 0.80f, spread = 0.10f, fill = resolvedMidLeaf)

        drawLeaf(baseX = 0.44f, baseY = 0.55f, tipX = 0.24f, tipY = 0.27f, spread = 0.105f, fill = resolvedMidLeaf)
        drawLeaf(baseX = 0.46f, baseY = 0.54f, tipX = 0.77f, tipY = 0.57f, spread = 0.105f, fill = resolvedBrightLeaf)

        drawLeaf(baseX = 0.60f, baseY = 0.38f, tipX = 0.48f, tipY = 0.13f, spread = 0.095f, fill = resolvedBrightLeaf)
        drawLeaf(baseX = 0.62f, baseY = 0.38f, tipX = 0.88f, tipY = 0.34f, spread = 0.095f, fill = resolvedMidLeaf)

        drawLeaf(baseX = 0.73f, baseY = 0.25f, tipX = 0.91f, tipY = 0.09f, spread = 0.09f, fill = resolvedBrightLeaf)
    }
}

/**
 * Outer continuous outline Path of the 🌿 branch emblem used for animated boundary highlights.
 */
fun buildMudeefBranchBoundaryPaths(
    originX: Float,
    originY: Float,
    logoSize: Float,
): List<Path> {
    val w = logoSize
    val h = logoSize

    fun leafPath(baseX: Float, baseY: Float, tipX: Float, tipY: Float, spread: Float): Path {
        val bx = originX + w * baseX
        val by = originY + h * baseY
        val tx = originX + w * tipX
        val ty = originY + h * tipY
        val dx = tx - bx
        val dy = ty - by
        val len = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len
        val wing = w * spread

        return Path().apply {
            moveTo(bx, by)
            cubicTo(
                bx + dx * 0.28f + nx * wing,
                by + dy * 0.28f + ny * wing,
                bx + dx * 0.72f + nx * (wing * 0.72f),
                by + dy * 0.72f + ny * (wing * 0.72f),
                tx,
                ty,
            )
            cubicTo(
                bx + dx * 0.72f - nx * (wing * 0.72f),
                by + dy * 0.72f - ny * (wing * 0.72f),
                bx + dx * 0.28f - nx * wing,
                by + dy * 0.28f - ny * wing,
                bx,
                by,
            )
            close()
        }
    }

    val stem = Path().apply {
        moveTo(originX + w * 0.17f, originY + h * 0.85f)
        quadraticTo(
            originX + w * 0.44f,
            originY + h * 0.56f,
            originX + w * 0.75f,
            originY + h * 0.24f,
        )
    }

    return listOf(
        stem,
        leafPath(0.28f, 0.72f, 0.11f, 0.45f, 0.10f),
        leafPath(0.30f, 0.71f, 0.61f, 0.80f, 0.10f),
        leafPath(0.44f, 0.55f, 0.24f, 0.27f, 0.105f),
        leafPath(0.46f, 0.54f, 0.77f, 0.57f, 0.105f),
        leafPath(0.60f, 0.38f, 0.48f, 0.13f, 0.095f),
        leafPath(0.62f, 0.38f, 0.88f, 0.34f, 0.095f),
        leafPath(0.73f, 0.25f, 0.91f, 0.09f, 0.09f),
    )
}
