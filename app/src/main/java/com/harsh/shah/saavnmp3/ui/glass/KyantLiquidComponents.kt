package com.harsh.shah.saavnmp3.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh

private fun Color.hasVibrantChroma(): Boolean {
    val maxC = maxOf(red, green, blue)
    val minC = minOf(red, green, blue)
    return (maxC - minC) > 0.12f
}

/**
 * Official Kyant0/AndroidLiquidGlass `LiquidButton` adapted with clean glass contrast
 * and subtle iOS Taptic haptics.
 */
@Composable
fun KyantLiquidButton(
    onClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    isInteractive: Boolean = true,
    tint: Color = Color.Unspecified,
    surfaceColor: Color = Color.Unspecified,
    borderColor: Color = Color.Unspecified,
    height: Dp = 44.dp,
    horizontalPadding: Dp = 16.dp,
    content: @Composable RowScope.() -> Unit
) {
    val colors = IosTheme.colors
    val isLight = !colors.isDark
    val haptics = LocalIosHaptics.current
    val animationScope = rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }

    val effectiveBlur = if (tint.isSpecified) 10f else 14f
    val borderMod = if (borderColor.isSpecified) {
        Modifier.border(0.9.dp, borderColor, Capsule())
    } else {
        Modifier
    }

    Row(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    if (tint.isSpecified && tint.hasVibrantChroma()) {
                        vibrancy()
                    }
                    blur(effectiveBlur.dp.toPx())
                    lens(10f.dp.toPx(), 18f.dp.toPx())
                },
                highlight = {
                    Highlight.Default.copy(alpha = if (isLight) 0.90f else 0.45f)
                },
                shadow = {
                    Shadow(
                        radius = 8f.dp,
                        color = Color.Black.copy(alpha = if (isLight) 0.08f else 0.24f)
                    )
                },
                layerBlock = if (isInteractive) {
                    {
                        val width = size.width
                        val heightPx = size.height

                        val progress = interactiveHighlight.pressProgress
                        val scale = lerp(1f, 1f + 4f.dp.toPx() / size.height, progress)

                        val maxOffset = size.minDimension
                        val initialDerivative = 0.05f
                        val offset = interactiveHighlight.offset
                        translationX = maxOffset * tanh(initialDerivative * offset.x / maxOffset)
                        translationY = maxOffset * tanh(initialDerivative * offset.y / maxOffset)

                        val maxDragScale = 4f.dp.toPx() / size.height
                        val offsetAngle = atan2(offset.y, offset.x)
                        scaleX =
                            scale +
                                maxDragScale * abs(cos(offsetAngle) * offset.x / size.maxDimension) *
                                (width / heightPx).fastCoerceAtMost(1f)
                        scaleY =
                            scale +
                                maxDragScale * abs(sin(offsetAngle) * offset.y / size.maxDimension) *
                                (heightPx / width).fastCoerceAtMost(1f)
                    }
                } else {
                    null
                },
                onDrawSurface = {
                    if (tint.isSpecified) {
                        val fillAlpha = if (tint.hasVibrantChroma() && tint.alpha > 0.65f) {
                            tint.alpha.coerceAtLeast(0.94f)
                        } else {
                            tint.alpha
                        }
                        drawRect(tint.copy(alpha = fillAlpha))
                    }
                    if (surfaceColor.isSpecified) {
                        drawRect(surfaceColor)
                    }
                }
            )
            .then(borderMod)
            .clickable(
                interactionSource = null,
                indication = if (isInteractive) null else LocalIndication.current,
                role = Role.Button,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .then(
                if (isInteractive) {
                    Modifier
                        .then(interactiveHighlight.modifier)
                        .then(interactiveHighlight.gestureModifier)
                } else {
                    Modifier
                }
            )
            .height(height)
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8f.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * Official Kyant0/AndroidLiquidGlass `LiquidToggle` with reliable tap-to-toggle anywhere
 * on the switch + damped drag refraction droplet + subtle Taptic toggle haptics.
 */
@Composable
fun KyantLiquidToggle(
    selected: () -> Boolean,
    onSelect: (Boolean) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val accentColor = colors.systemGreen
    val trackColor =
        if (!colors.isDark) Color(0xFFD1D1D6)
        else Color(0xFF39393D)

    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val dragWidth = with(density) { 19f.dp.toPx() }
    val dragThresholdPx = with(density) { 4f.dp.toPx() }
    val animationScope = rememberCoroutineScope()
    var didDrag by remember { mutableStateOf(false) }
    var totalDragX by remember { mutableFloatStateOf(0f) }
    var fraction by remember { mutableFloatStateOf(if (selected()) 1f else 0f) }
    val dampedDragAnimation = remember(animationScope) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = fraction,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.42f,
            onDragStarted = {
                didDrag = false
                totalDragX = 0f
                fraction = if (currentSelected()) 1f else 0f
            },
            onDragStopped = {
                if (didDrag) {
                    val next = fraction >= 0.5f
                    val nextFraction = if (next) 1f else 0f
                    fraction = nextFraction
                    haptics.toggle(next)
                    animateToValue(nextFraction)
                    if (next != currentSelected()) {
                        currentOnSelect(next)
                    }
                    didDrag = false
                } else {
                    val next = !currentSelected()
                    val nextFraction = if (next) 1f else 0f
                    fraction = nextFraction
                    haptics.toggle(next)
                    animateToValue(nextFraction)
                    currentOnSelect(next)
                }
            },
            onDragCancelled = {
                didDrag = false
                totalDragX = 0f
                val restored = if (currentSelected()) 1f else 0f
                fraction = restored
                animateToValue(restored)
            },
            onDrag = { _, dragAmount ->
                totalDragX += dragAmount.x
                if (!didDrag && abs(totalDragX) > dragThresholdPx) {
                    didDrag = true
                }
                if (didDrag) {
                    val delta = dragAmount.x / dragWidth
                    fraction =
                        if (isLtr) (fraction + delta).fastCoerceIn(0f, 1f)
                        else (fraction - delta).fastCoerceIn(0f, 1f)
                }
            }
        )
    }
    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { fraction }
            .collectLatest { f ->
                dampedDragAnimation.updateValue(f)
            }
    }
    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { currentSelected() }
            .collectLatest { isSelected ->
                val target = if (isSelected) 1f else 0f
                if (target != fraction) {
                    fraction = target
                    dampedDragAnimation.animateToValue(target)
                }
            }
    }

    val trackBackdrop = rememberLayerBackdrop()

    Box(
        modifier
            .semantics {
                role = Role.Switch
            }
            .then(dampedDragAnimation.modifier),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .layerBackdrop(trackBackdrop)
                .clip(Capsule())
                .drawBehind {
                    val f = dampedDragAnimation.value
                    drawRect(lerp(trackColor, accentColor, f))
                }
                .size(58f.dp, 30f.dp)
        )

        Box(
            Modifier
                .graphicsLayer {
                    val f = dampedDragAnimation.value
                    val padding = 2.5f.dp.toPx()
                    translationX =
                        if (isLtr) lerp(padding, padding + dragWidth, f)
                        else lerp(-padding, -(padding + dragWidth), f)
                }
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(
                        backdrop,
                        rememberBackdrop(trackBackdrop) { drawBackdrop ->
                            val progress = dampedDragAnimation.pressProgress
                            val scaleX = lerp(2f / 3f, 0.75f, progress)
                            val scaleY = lerp(0f, 0.75f, progress)
                            scale(scaleX, scaleY) {
                                drawBackdrop()
                            }
                        }
                    ),
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        blur(8f.dp.toPx() * (1f - progress))
                        lens(
                            5f.dp.toPx() * progress,
                            10f.dp.toPx() * progress,
                            chromaticAberration = true
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Ambient.copy(
                            width = Highlight.Ambient.width / 1.5f,
                            blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                            alpha = progress
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 4f.dp,
                            color = Color.Black.copy(alpha = 0.08f)
                        )
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = 4f.dp * progress,
                            alpha = progress
                        )
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 50f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(Color.White.copy(alpha = 1f - progress))
                    }
                )
                .size(34f.dp, 25f.dp)
        )
    }
}

/**
 * Official Kyant0/AndroidLiquidGlass `LiquidSlider` with full-track touch + drag scrubbing,
 * refracting chromatic-aberration capsule lens thumb, and milestone Taptic haptics.
 */
@Composable
fun KyantLiquidSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    visibilityThreshold: Float,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    accentColor: Color = IosTheme.colors.accent,
    trackColor: Color = Color.White.copy(alpha = 0.24f),
    bufferedFraction: Float = 0f
) {
    val haptics = LocalIosHaptics.current
    val trackBackdrop = rememberLayerBackdrop()

    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(36.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val trackWidth = constraints.maxWidth.coerceAtLeast(1)
        val currentTrackWidth by rememberUpdatedState(trackWidth)
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val dragSlopPx = with(density) { 4f.dp.toPx() }
        val thumbRadiusPx = with(density) { 20f.dp.toPx() }
        val animationScope = rememberCoroutineScope()

        var isInteracting by remember { mutableStateOf(false) }
        var didDrag by remember { mutableStateOf(false) }
        var downX by remember { mutableFloatStateOf(0f) }
        var totalDragX by remember { mutableFloatStateOf(0f) }
        var activeValue by remember { mutableFloatStateOf(value()) }
        var lastTickBucket by remember { mutableIntStateOf(-1) }

        fun valueFromX(x: Float): Float {
            val w = currentTrackWidth.coerceAtLeast(1)
            val norm = (x / w.toFloat()).coerceIn(0f, 1f)
            val span = valueRange.endInclusive - valueRange.start
            return (if (isLtr) valueRange.start + span * norm else valueRange.endInclusive - span * norm)
                .coerceIn(valueRange)
        }

        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = value(),
                valueRange = valueRange,
                visibilityThreshold = visibilityThreshold,
                initialScale = 1f,
                pressedScale = 1.45f,
                consumeHorizontalDrag = true,
                onDragStarted = { position ->
                    isInteracting = true
                    didDrag = false
                    downX = position.x
                    totalDragX = 0f
                    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f)
                    val curVal = currentValue()
                    val touchedVal = valueFromX(position.x)
                    val thumbHitSpan = span * (thumbRadiusPx / currentTrackWidth.coerceAtLeast(1))
                    activeValue = if (abs(touchedVal - curVal) <= thumbHitSpan) curVal else touchedVal
                    val norm = ((activeValue - valueRange.start) / span).coerceIn(0f, 1f)
                    lastTickBucket = (norm * 20).toInt()
                    haptics.tick()
                },
                onDragStopped = {
                    val finalVal = if (didDrag) {
                        activeValue
                    } else {
                        valueFromX(downX).also { clicked ->
                            activeValue = clicked
                            animateToValue(clicked)
                        }
                    }
                    isInteracting = false
                    didDrag = false
                    currentOnValueChange(finalVal)
                    haptics.tick()
                    currentOnValueChangeFinished()
                },
                onDragCancelled = {
                    isInteracting = false
                    didDrag = false
                    updateValue(currentValue())
                },
                onDrag = { _, dragAmount ->
                    totalDragX += dragAmount.x
                    if (!didDrag && abs(totalDragX) > dragSlopPx) {
                        didDrag = true
                        snapValue(activeValue)
                        currentOnValueChange(activeValue)
                    }
                    if (didDrag && dragAmount.x != 0f) {
                        val span = valueRange.endInclusive - valueRange.start
                        val w = currentTrackWidth.coerceAtLeast(1)
                        val delta = span * (dragAmount.x / w.toFloat())
                        activeValue = (if (isLtr) activeValue + delta else activeValue - delta)
                            .coerceIn(valueRange)
                        snapValue(activeValue)
                        val norm = ((activeValue - valueRange.start) / span.coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
                        val bucket = (norm * 20).toInt()
                        if (bucket != lastTickBucket) {
                            lastTickBucket = bucket
                            haptics.tick()
                        }
                        currentOnValueChange(activeValue)
                    }
                }
            )
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentValue() }
                .collectLatest { v ->
                    if (!isInteracting && dampedDragAnimation.targetValue != v) {
                        dampedDragAnimation.updateValue(v)
                    }
                }
        }

        Box(
            Modifier
                .fillMaxSize()
                .then(dampedDragAnimation.modifier),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(Modifier.layerBackdrop(trackBackdrop)) {
                Box(
                    Modifier
                        .clip(Capsule())
                        .background(trackColor)
                        .height(6f.dp)
                        .fillMaxWidth()
                )

                if (bufferedFraction > 0f) {
                    Box(
                        Modifier
                            .clip(Capsule())
                            .background(accentColor.copy(alpha = 0.25f))
                            .height(6f.dp)
                            .fillMaxWidth(bufferedFraction.coerceIn(0f, 1f))
                    )
                }

                Box(
                    Modifier
                        .clip(Capsule())
                        .background(accentColor)
                        .height(6f.dp)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val width = (constraints.maxWidth * dampedDragAnimation.progress).fastRoundToInt()
                            layout(width, placeable.height) {
                                placeable.place(0, 0)
                            }
                        }
                )
            }

            Box(
                Modifier
                    .graphicsLayer {
                        translationX =
                            (-size.width / 2f + trackWidth * dampedDragAnimation.progress)
                                .fastCoerceIn(-size.width / 4f, trackWidth - size.width * 3f / 4f) * if (isLtr) 1f else -1f
                    }
                    .drawBackdrop(
                        backdrop = rememberCombinedBackdrop(
                            backdrop,
                            rememberBackdrop(trackBackdrop) { drawBackdrop ->
                                val progress = dampedDragAnimation.pressProgress
                                val scaleX = lerp(2f / 3f, 1f, progress)
                                val scaleY = lerp(0f, 1f, progress)
                                scale(scaleX, scaleY) {
                                    drawBackdrop()
                                }
                            }
                        ),
                        shape = { Capsule() },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            blur(8f.dp.toPx() * (1f - progress))
                            lens(
                                10f.dp.toPx() * progress,
                                14f.dp.toPx() * progress,
                                chromaticAberration = true
                            )
                        },
                        highlight = {
                            val progress = dampedDragAnimation.pressProgress
                            Highlight.Ambient.copy(
                                width = Highlight.Ambient.width / 1.5f,
                                blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                                alpha = progress
                            )
                        },
                        shadow = {
                            Shadow(
                                radius = 4f.dp,
                                color = Color.Black.copy(alpha = 0.14f)
                            )
                        },
                        innerShadow = {
                            val progress = dampedDragAnimation.pressProgress
                            InnerShadow(
                                radius = 4f.dp * progress,
                                alpha = progress
                            )
                        },
                        layerBlock = {
                            scaleX = dampedDragAnimation.scaleX
                            scaleY = dampedDragAnimation.scaleY
                            val velocity = dampedDragAnimation.velocity / 10f
                            scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                            scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                        },
                        onDrawSurface = {
                            val progress = dampedDragAnimation.pressProgress
                            drawRect(Color.White.copy(alpha = 1f - progress))
                        }
                    )
                    .size(36f.dp, 22f.dp)
            )
        }
    }
}

internal val LocalLiquidBottomTabScale = staticCompositionLocalOf { { 1f } }

/**
 * Official Kyant0/AndroidLiquidGlass `LiquidBottomTab`.
 */
@Composable
fun RowScope.KyantLiquidBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val haptics = LocalIosHaptics.current
    val scale = LocalLiquidBottomTabScale.current
    Column(
        modifier
            .clip(Capsule())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val s = scale()
                scaleX = s
                scaleY = s
            },
        verticalArrangement = Arrangement.spacedBy(2f.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

/**
 * Official Kyant0/AndroidLiquidGlass `LiquidBottomTabs` with interactive draggable
 * lens capsule, chromatic aberration, magnified accent layer, and tab-crossing Taptic ticks.
 */
@Composable
fun KyantLiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val isLightTheme = !colors.isDark
    val accentColor = colors.accent
    val containerColor =
        if (isLightTheme) Color(0xFFF6F6F9).copy(0.84f)
        else Color(0xFF16161B).copy(0.84f)

    val currentSelectedTabIndex by rememberUpdatedState(selectedTabIndex)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val tabsBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount.coerceAtLeast(1)
        }
        val currentTabWidth by rememberUpdatedState(tabWidth)

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth.coerceAtLeast(1)).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val liveSelectedIndex = selectedTabIndex().fastCoerceIn(0, (tabsCount - 1).coerceAtLeast(0))
        var lastDragRoundedIndex by remember { mutableIntStateOf(liveSelectedIndex) }

        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = liveSelectedIndex.toFloat(),
                valueRange = 0f..(tabsCount - 1).coerceAtLeast(0).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                consumeHorizontalDrag = true,
                onDragStarted = {
                    lastDragRoundedIndex = targetValue.fastRoundToInt()
                },
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, (tabsCount - 1).coerceAtLeast(0))
                    animateToValue(targetIndex.toFloat())
                    if (targetIndex != currentSelectedTabIndex()) {
                        haptics.confirm()
                        currentOnTabSelected(targetIndex)
                    }
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            spring(1f, 300f, 0.5f)
                        )
                    }
                },
                onDragCancelled = {
                    val fallbackIndex = currentSelectedTabIndex().fastCoerceIn(0, (tabsCount - 1).coerceAtLeast(0))
                    animateToValue(fallbackIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    val w = currentTabWidth.coerceAtLeast(1f)
                    val nextVal = (targetValue + dragAmount.x / w * if (isLtr) 1f else -1f)
                        .fastCoerceIn(0f, (tabsCount - 1).coerceAtLeast(0).toFloat())
                    val rounded = nextVal.fastRoundToInt()
                    if (rounded != lastDragRoundedIndex) {
                        lastDragRoundedIndex = rounded
                        haptics.tick()
                    }
                    updateValue(nextVal)
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }

        LaunchedEffect(liveSelectedIndex) {
            if (dampedDragAnimation.targetValue.fastRoundToInt() != liveSelectedIndex ||
                abs(dampedDragAnimation.targetValue - liveSelectedIndex.toFloat()) > 0.01f
            ) {
                dampedDragAnimation.animateToValue(liveSelectedIndex.toFloat())
            }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        Row(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        blur(10f.dp.toPx())
                        lens(24f.dp.toPx(), 24f.dp.toPx())
                    },
                    layerBlock = {
                        val progress = dampedDragAnimation.pressProgress
                        val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                        scaleX = scale
                        scaleY = scale
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .then(interactiveHighlight.modifier)
                .height(64f.dp)
                .fillMaxWidth()
                .padding(4f.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )

        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
            }
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer {
                        translationX = panelOffset
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(
                                24f.dp.toPx() * progress,
                                24f.dp.toPx() * progress
                            )
                        },
                        highlight = {
                            val progress = dampedDragAnimation.pressProgress
                            Highlight.Default.copy(alpha = progress)
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .then(interactiveHighlight.modifier)
                    .height(56f.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4f.dp)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }

        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                .graphicsLayer {
                    translationX =
                        if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        lens(
                            10f.dp.toPx() * progress,
                            14f.dp.toPx() * progress,
                            chromaticAberration = true
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Default.copy(alpha = progress)
                    },
                    shadow = {
                        val progress = dampedDragAnimation.pressProgress
                        Shadow(alpha = progress)
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = 8f.dp * progress,
                            alpha = progress
                        )
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(
                            if (isLightTheme) Color.Black.copy(0.08f)
                            else Color.White.copy(0.14f),
                            alpha = 1f - progress
                        )
                        drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    }
                )
                .height(56f.dp)
                .fillMaxWidth(1f / tabsCount.coerceAtLeast(1))
        )
    }
}
