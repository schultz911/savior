package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioForestBg
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioForestMuted
import com.example.ui.theme.SavioPistachio
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val WatermarkOvershootEasing = CubicBezierEasing(0.16f, 1.08f, 0.3f, 1f)
private val CrispDecelEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/**
 * Shared Split-Canvas Horizon launch shell used by both [SavioSplashOverlay]
 * and [BiometricLockOverlay]:
 * - Deep Banknote Forest upper hero with oversized translucent Savio₹ watermark zooming in place
 * - Editorial Savio₹ wordmark and subtitle sliding cleanly in from the left
 * - Warm Ivory 28dp top-rounded split sheet sliding decisively up from the bottom
 */
@Composable
internal fun SplitCanvasLaunchShell(
    subtitle: String,
    modifier: Modifier = Modifier,
    topBadge: (@Composable () -> Unit)? = null,
    sheetTopContent: @Composable ColumnScope.(leftSlideOffsetPx: Float) -> Unit,
    sheetBottomContent: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val slideDistancePx = with(density) { 44.dp.toPx() }

    val isReducedMotion = com.example.ui.theme.rememberIsReducedMotion()
    val watermarkScale = remember { Animatable(if (isReducedMotion) 1f else 0.32f) }
    val watermarkAlpha = remember { Animatable(if (isReducedMotion) 0.13f else 0f) }
    val pillProgress = remember { Animatable(if (isReducedMotion) 1f else 0f) }
    val wordmarkProgress = remember { Animatable(if (isReducedMotion) 1f else 0f) }
    val subtitleProgress = remember { Animatable(if (isReducedMotion) 1f else 0f) }
    val sheetProgress = remember { Animatable(if (isReducedMotion) 1f else 0f) }

    LaunchedEffect(isReducedMotion) {
        if (isReducedMotion) {
            watermarkScale.snapTo(1f)
            watermarkAlpha.snapTo(0.13f)
            pillProgress.snapTo(1f)
            wordmarkProgress.snapTo(1f)
            subtitleProgress.snapTo(1f)
            sheetProgress.snapTo(1f)
            return@LaunchedEffect
        }
        launch {
            watermarkScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 380, easing = WatermarkOvershootEasing)
            )
        }
        launch {
            watermarkAlpha.animateTo(
                targetValue = 0.13f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            )
        }
        launch {
            delay(80)
            pillProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = CrispDecelEasing)
            )
        }
        launch {
            delay(80)
            sheetProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 300, easing = CrispDecelEasing)
            )
        }
        launch {
            delay(100)
            wordmarkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = CrispDecelEasing)
            )
        }
        launch {
            delay(140)
            subtitleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = CrispDecelEasing)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SavioForestBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Upper 60% Deep Banknote Forest Hero
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.60f)
                    .clipToBounds()
            ) {
                // Translucent Banknote Dual-Tone logo watermark zooming in place
                Image(
                    painter = painterResource(id = R.drawable.ic_savio_watermark),
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 46.dp, y = 72.dp)
                        .size(268.dp)
                        .graphicsLayer {
                            scaleX = watermarkScale.value
                            scaleY = watermarkScale.value
                            alpha = watermarkAlpha.value
                        }
                )

                // Optional top-left status badge (e.g., Vault Locked on Privacy Unlock)
                if (topBadge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = 28.dp, top = 16.dp)
                            .graphicsLayer {
                                alpha = pillProgress.value
                                translationX = -slideDistancePx * (1f - pillProgress.value)
                            }
                    ) {
                        topBadge()
                    }
                }

                // Lower-left editorial wordmark & subtitle sliding in from the left
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 28.dp, end = 28.dp, bottom = 40.dp)
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = SavioForestInk)) {
                                append("Savio")
                            }
                            withStyle(SpanStyle(color = SavioPistachio)) {
                                append("₹")
                            }
                        },
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 46.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-1.6).sp,
                            lineHeight = 48.sp
                        ),
                        modifier = Modifier.graphicsLayer {
                            alpha = wordmarkProgress.value
                            translationX = -slideDistancePx * (1f - wordmarkProgress.value)
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = SavioForestMuted,
                        modifier = Modifier.graphicsLayer {
                            alpha = subtitleProgress.value
                            translationX = -slideDistancePx * (1f - subtitleProgress.value)
                        }
                    )
                }
            }

            // Lower 40% Rising 28dp Warm Ivory Split Sheet
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.40f)
                    .graphicsLayer {
                        translationY = size.height * (1f - sheetProgress.value)
                    },
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = GlassBackground
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(androidx.compose.foundation.rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 28.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        sheetTopContent(slideDistancePx)
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        sheetBottomContent()
                    }
                }
            }
        }
    }
}

@Composable
internal fun LeftSlideReveal(
    delayMillis: Int,
    slideDistancePx: Float,
    durationMillis: Int = 460,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMillis.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMillis, easing = CrispDecelEasing)
        )
    }
    Box(
        modifier = Modifier.graphicsLayer {
            alpha = progress.value
            translationX = -slideDistancePx * (1f - progress.value)
        }
    ) {
        content()
    }
}

/**
 * Animated Split-Canvas Horizon launch splash overlay.
 * Plays once on cold launch (~1.4s), then fades smoothly into the Dashboard
 * (or hands off to [BiometricLockOverlay] when biometric lock is active).
 */
@Composable
fun SavioSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(visible) {
        if (visible) {
            delay(1400L)
            onFinished()
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        val barProgress = remember { Animatable(0.06f) }
        LaunchedEffect(Unit) {
            delay(360L)
            barProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 950, easing = CrispDecelEasing)
            )
        }

        SplitCanvasLaunchShell(
            subtitle = "Private personal ledger",
            modifier = Modifier.testTag("savio_splash_overlay"),
            sheetTopContent = { slidePx ->
                LeftSlideReveal(delayMillis = 340, slideDistancePx = slidePx, durationMillis = 480) {
                    Text(
                        text = "Be the savior your money needs.",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            lineHeight = 26.sp
                        ),
                        color = SavioSlateDark
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                val pillars = listOf(
                    "Instant local SMS ledger",
                    "Zero cloud sync or tracking",
                    "Encrypted Vault exports and local snapshots"
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    pillars.forEachIndexed { index, label ->
                        LeftSlideReveal(
                            delayMillis = 390 + index * 60,
                            slideDistancePx = slidePx,
                            durationMillis = 440
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(SavioForestBg)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = SavioSlateBody
                                )
                            }
                        }
                    }
                }
            },
            sheetBottomContent = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Opening local ledger",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = SavioSlateMuted
                        )
                        Text(
                            text = "Local-first",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = SavioSlateMuted
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(GlassCardBorder)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .graphicsLayer {
                                    scaleX = barProgress.value
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .clip(CircleShape)
                                .background(SavioForestBg)
                        )
                    }
                }
            }
        )
    }
}
