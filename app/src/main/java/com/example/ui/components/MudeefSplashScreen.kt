package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldLightGlow
import com.example.ui.theme.EmeraldSoft
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Full-screen splash overlay:
 * 1) Displays the full botanical leaf backdrop edge-to-edge.
 * 2) Splits the backdrop smoothly from the center into 4 quadrants that slide out and vanish
 *    into each of the 4 corners.
 * 3) Reveals the glossy herb branch emoji (🌿) centered on a pure white background with
 *    "Mudeef . مضيف" displayed directly underneath it.
 */
@Composable
fun MudeefAnimatedSplashOverlay(
    visible: Boolean,
    isArabic: Boolean,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(420)),
    ) {
        val backdropBitmap = ImageBitmap.imageResource(id = R.drawable.splash_leaf_backdrop)
        val splitProgress = remember { Animatable(0f) }
        val centerReveal = remember { Animatable(0f) }

        LaunchedEffect(Unit) {
            delay(460)
            splitProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            )
        }

        LaunchedEffect(Unit) {
            delay(540)
            centerReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 760, easing = FastOutSlowInEasing),
            )
        }

        val infiniteTransition = rememberInfiniteTransition(label = "mudeef_splash_halo")
        val ringSweep by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "splash_ring_sweep",
        )

        val split = splitProgress.value
        val reveal = centerReveal.value
        val logoScale = 0.72f + (0.28f * reveal)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .testTag("mudeef_splash_screen"),
            contentAlignment = Alignment.Center,
        ) {
            // Centered herb_emoji 🌿 + "Mudeef . مضيف" revealed as the 4 backdrop quadrants part
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .graphicsLayer {
                        alpha = reveal
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(180.dp)
                        .graphicsLayer {
                            scaleX = logoScale
                            scaleY = logoScale
                        },
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    EmeraldSoft,
                                    EmeraldLightGlow.copy(alpha = 0.35f),
                                    Color.Transparent,
                                ),
                                center = center,
                                radius = size.minDimension * 0.50f,
                            ),
                            radius = size.minDimension * 0.50f,
                            center = center,
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    EmeraldBright.copy(alpha = 0.55f),
                                    Color.White.copy(alpha = 0.9f),
                                    EmeraldLightGlow.copy(alpha = 0.6f),
                                    Color.Transparent,
                                ),
                                center = center,
                            ),
                            startAngle = ringSweep,
                            sweepAngle = 110f,
                            useCenter = false,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(144.dp)
                            .background(Color.White.copy(alpha = 0.94f), CircleShape),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.mudeef_herb_logo),
                            contentDescription = "Mudeef herb logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(116.dp)
                                .testTag("splash_herb_logo"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "Mudeef . مضيف",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                    ),
                    color = EmeraldDeep,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("splash_brand_title"),
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (isArabic) "مساعدك الذكي للطلبات والمتاجر" else "Your Smart Ordering Concierge",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            // Full-screen attached botanical backdrop split seamlessly from center toward the 4 corners
            if (split < 0.999f) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("splash_backdrop_split"),
                ) {
                    val viewW = size.width
                    val viewH = size.height
                    if (viewW <= 2f || viewH <= 2f) return@Canvas

                    val bmpW = backdropBitmap.width
                    val bmpH = backdropBitmap.height
                    if (bmpW < 2 || bmpH < 2) return@Canvas

                    val cropScale = max(viewW / bmpW.toFloat(), viewH / bmpH.toFloat())
                    val visSrcW = viewW / cropScale
                    val visSrcH = viewH / cropScale
                    val srcLeft = (bmpW - visSrcW) / 2f
                    val srcTop = (bmpH - visSrcH) / 2f

                    val srcLeftInt = srcLeft.roundToInt().coerceIn(0, bmpW - 2)
                    val srcTopInt = srcTop.roundToInt().coerceIn(0, bmpH - 2)
                    val srcRightInt = (srcLeft + visSrcW).roundToInt().coerceIn(srcLeftInt + 2, bmpW)
                    val srcBottomInt = (srcTop + visSrcH).roundToInt().coerceIn(srcTopInt + 2, bmpH)
                    val srcMidX = ((srcLeftInt + srcRightInt) / 2).coerceIn(srcLeftInt + 1, srcRightInt - 1)
                    val srcMidY = ((srcTopInt + srcBottomInt) / 2).coerceIn(srcTopInt + 1, srcBottomInt - 1)

                    val leftSrcW = (srcMidX - srcLeftInt).coerceAtLeast(1)
                    val rightSrcW = (srcRightInt - srcMidX).coerceAtLeast(1)
                    val topSrcH = (srcMidY - srcTopInt).coerceAtLeast(1)
                    val bottomSrcH = (srcBottomInt - srcMidY).coerceAtLeast(1)

                    val midDstX = (viewW / 2f).roundToInt()
                    val midDstY = (viewH / 2f).roundToInt()
                    val rightDstW0 = (viewW.roundToInt() - midDstX).coerceAtLeast(1)
                    val bottomDstH0 = (viewH.roundToInt() - midDstY).coerceAtLeast(1)

                    val quadAlpha = (1f - (split * 1.06f)).coerceIn(0f, 1f)
                    val shrinkFactor = 1f - (0.16f * split)
                    val shiftX = (viewW / 2f) * 1.12f * split
                    val shiftY = (viewH / 2f) * 1.12f * split

                    val tlW = (midDstX * shrinkFactor).roundToInt().coerceAtLeast(1)
                    val tlH = (midDstY * shrinkFactor).roundToInt().coerceAtLeast(1)
                    val trW = (rightDstW0 * shrinkFactor).roundToInt().coerceAtLeast(1)
                    val blH = (bottomDstH0 * shrinkFactor).roundToInt().coerceAtLeast(1)

                    // Top-Left quadrant -> splits diagonally and vanishes into top-left corner
                    drawImage(
                        image = backdropBitmap,
                        srcOffset = IntOffset(srcLeftInt, srcTopInt),
                        srcSize = IntSize(leftSrcW, topSrcH),
                        dstOffset = IntOffset((-shiftX).roundToInt(), (-shiftY).roundToInt()),
                        dstSize = IntSize(tlW, tlH),
                        alpha = quadAlpha,
                    )

                    // Top-Right quadrant -> splits diagonally and vanishes into top-right corner
                    drawImage(
                        image = backdropBitmap,
                        srcOffset = IntOffset(srcMidX, srcTopInt),
                        srcSize = IntSize(rightSrcW, topSrcH),
                        dstOffset = IntOffset((midDstX + shiftX).roundToInt(), (-shiftY).roundToInt()),
                        dstSize = IntSize(trW, tlH),
                        alpha = quadAlpha,
                    )

                    // Bottom-Left quadrant -> splits diagonally and vanishes into bottom-left corner
                    drawImage(
                        image = backdropBitmap,
                        srcOffset = IntOffset(srcLeftInt, srcMidY),
                        srcSize = IntSize(leftSrcW, bottomSrcH),
                        dstOffset = IntOffset((-shiftX).roundToInt(), (midDstY + shiftY).roundToInt()),
                        dstSize = IntSize(tlW, blH),
                        alpha = quadAlpha,
                    )

                    // Bottom-Right quadrant -> splits diagonally and vanishes into bottom-right corner
                    drawImage(
                        image = backdropBitmap,
                        srcOffset = IntOffset(srcMidX, srcMidY),
                        srcSize = IntSize(rightSrcW, bottomSrcH),
                        dstOffset = IntOffset((midDstX + shiftX).roundToInt(), (midDstY + shiftY).roundToInt()),
                        dstSize = IntSize(trW, blH),
                        alpha = quadAlpha,
                    )
                }
            }
        }
    }
}
