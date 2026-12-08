package com.harsh.shah.saavnmp3.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.harsh.shah.saavnmp3.ui.glass.InteractiveHighlight
import com.harsh.shah.saavnmp3.ui.glass.KyantLiquidBottomTab
import com.harsh.shah.saavnmp3.ui.glass.KyantLiquidBottomTabs
import com.harsh.shah.saavnmp3.ui.glass.KyantLiquidButton
import com.harsh.shah.saavnmp3.ui.glass.KyantLiquidSlider
import com.harsh.shah.saavnmp3.ui.glass.KyantLiquidToggle
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val LocalLiquidBackdrop = staticCompositionLocalOf<Backdrop?> { null }

enum class GlassProminence {
    Regular,
    Clear,
    Prominent
}

/**
 * Core iOS 26 Liquid Glass container backed by Kyant0/AndroidLiquidGlass (`drawBackdrop`).
 * Renders live frosted blur, vibrancy, curved-edge lens refraction, specular highlight,
 * and soft physical shadow over the provided [backdrop].
 */
@Composable
fun LiquidGlassSurface(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedRectangle(24.dp),
    prominence: GlassProminence = GlassProminence.Regular,
    tintColor: Color? = null,
    blurRadius: Dp = 18.dp,
    refractionHeight: Dp = 10.dp,
    refractionAmount: Dp = 20.dp,
    enableShadow: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glass_press_scale"
    )

    val surfaceOverlay = tintColor ?: when (prominence) {
        GlassProminence.Clear -> if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.28f)
        GlassProminence.Regular -> colors.glassSurface
        GlassProminence.Prominent -> colors.glassSurfaceElevated
    }

    val clickableMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null
        ) {
            haptics.tap()
            onClick()
        }
    } else {
        Modifier
    }

    val backdropMod = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(blurRadius.toPx())
                lens(
                    refractionHeight.toPx(),
                    refractionAmount.toPx(),
                    depthEffect = true,
                    chromaticAberration = true
                )
            },
            highlight = { Highlight.Default },
            shadow = if (enableShadow) ({ Shadow.Default }) else null,
            layerBlock = {
                scaleX = pressScale
                scaleY = pressScale
            },
            onDrawSurface = {
                drawRect(surfaceOverlay)
            }
        )
    } else {
        Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(surfaceOverlay)
            .border(0.75.dp, colors.glassStroke, shape)
    }

    Box(
        modifier = modifier
            .then(backdropMod)
            .then(clickableMod),
        content = content
    )
}

/**
 * Spring-animated iOS Liquid Glass pill button backed by Kyant0's `LiquidButton`
 * with InteractiveHighlight shader & jelly drag physics when a backdrop is present.
 */
@Composable
fun LiquidPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    tint: Color? = null,
    borderColor: Color? = null,
    height: Dp = 44.dp,
    horizontalPadding: Dp = 18.dp,
    content: @Composable RowScope.() -> Unit
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current

    if (backdrop != null) {
        val defaultFrostedSurface = if (!colors.isDark) {
            Color.White.copy(alpha = 0.86f)
        } else {
            Color(0xFF1E1E24).copy(alpha = 0.84f)
        }
        KyantLiquidButton(
            onClick = onClick,
            backdrop = backdrop,
            modifier = modifier,
            tint = tint ?: Color.Unspecified,
            surfaceColor = if (tint == null) defaultFrostedSurface else Color.Unspecified,
            borderColor = borderColor ?: Color.Unspecified,
            height = height,
            horizontalPadding = horizontalPadding,
            content = content
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pill_scale"
    )
    val surfaceColor = tint ?: colors.glassSurface

    Row(
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(Capsule())
            .background(surfaceColor)
            .border(0.75.dp, colors.glassStroke, Capsule())
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content
    )
}

/**
 * Circular Liquid Glass icon button (40dp-48dp standard iOS glass button).
 */
@Composable
fun LiquidIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    tint: Color? = null,
    borderColor: Color? = null,
    iconTint: Color? = null
) {
    val colors = IosTheme.colors
    LiquidPillButton(
        onClick = onClick,
        backdrop = backdrop,
        tint = tint,
        borderColor = borderColor,
        height = size,
        horizontalPadding = 0.dp,
        modifier = modifier.size(size)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint ?: colors.label,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Authentic iOS 26 Liquid Glass UISwitch backed by Kyant0's `LiquidToggle`
 * (refracting chromatic-aberration droplet + damped drag physics + Taptic toggle haptics).
 */
@Composable
fun LiquidToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalLiquidBackdrop.current
) {
    if (backdrop != null) {
        KyantLiquidToggle(
            selected = { checked },
            onSelect = onCheckedChange,
            backdrop = backdrop,
            modifier = modifier
        )
        return
    }

    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.systemGreen else if (colors.isDark) Color(0xFF39393D) else Color(0xFFE9E9EA),
        animationSpec = tween(220),
        label = "toggle_track"
    )
    val thumbProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "toggle_thumb"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isPressed) 32.dp else 26.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "toggle_thumb_w"
    )

    val density = LocalDensity.current
    val trackWidthDp = 54.dp
    val trackHeightDp = 31.dp
    val paddingDp = 2.5.dp

    Box(
        modifier = modifier
            .size(width = trackWidthDp, height = trackHeightDp)
            .clip(Capsule())
            .background(trackColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                val next = !checked
                haptics.toggle(next)
                onCheckedChange(next)
            }
            .padding(paddingDp),
        contentAlignment = Alignment.CenterStart
    ) {
        val maxOffsetPx = with(density) { (trackWidthDp - paddingDp * 2 - thumbWidth).toPx() }
        val offsetX = (maxOffsetPx * thumbProgress).roundToInt()
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX, 0) }
                .size(width = thumbWidth, height = 26.dp)
                .clip(Capsule())
                .background(Color.White)
        )
    }
}

/**
 * Authentic iOS 26 Liquid Glass segmented control with sliding glass pill indicator
 * and subtle tick haptics on selection.
 */
@Composable
fun LiquidSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalLiquidBackdrop.current
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    var totalWidthPx by remember { mutableIntStateOf(0) }

    val trackTint = if (colors.isDark) Color(0xFF1C1C1E).copy(alpha = 0.75f) else Color(0xFFE5E5EA).copy(alpha = 0.78f)
    val pillTint = if (colors.isDark) Color(0xFF3A3A3F).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.92f)

    BoxWithConstraints(
        modifier = modifier
            .height(38.dp)
            .clip(Capsule())
            .background(trackTint)
            .border(0.5.dp, colors.separator, Capsule())
            .onSizeChanged { totalWidthPx = it.width }
            .padding(3.dp)
    ) {
        val count = items.size.coerceAtLeast(1)
        val segmentWidth = maxWidth / count
        val animatedIndex by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "seg_indicator"
        )

        val indicatorMod = if (backdrop != null) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    blur(10.dp.toPx())
                    lens(6.dp.toPx(), 12.dp.toPx(), chromaticAberration = true)
                },
                highlight = { Highlight.Default },
                shadow = { Shadow.Default },
                onDrawSurface = { drawRect(pillTint) }
            )
        } else {
            Modifier
                .clip(Capsule())
                .background(pillTint)
        }

        Box(
            modifier = Modifier
                .offset(x = segmentWidth * animatedIndex)
                .width(segmentWidth)
                .fillMaxHeight()
                .then(indicatorMod)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(Capsule())
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (idx != selectedIndex) {
                                haptics.tick()
                                onSelect(idx)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (isSelected) colors.label else colors.secondaryLabel
                    )
                }
            }
        }
    }
}

/**
 * Interactive Apple Music iOS 26 scrubber backed by Kyant0's `LiquidSlider`
 * (refracting chromatic-aberration lens droplet + damped drag + milestone Taptic haptics).
 */
@Composable
fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    bufferedFraction: Float = 0f,
    accentColor: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.24f),
    backdrop: Backdrop? = null
) {
    if (backdrop != null) {
        KyantLiquidSlider(
            value = { value.coerceIn(0f, 1f) },
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            backdrop = backdrop,
            accentColor = accentColor,
            trackColor = trackColor,
            bufferedFraction = bufferedFraction,
            modifier = modifier
        )
        return
    }

    val haptics = LocalIosHaptics.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(value.coerceIn(0f, 1f)) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }
    var widthPx by remember { mutableIntStateOf(1) }

    val displayFraction = if (isDragging) dragFraction else value.coerceIn(0f, 1f)
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 9.dp else 5.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "slider_height"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                    haptics.tick()
                    onValueChange(frac)
                    onValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val frac = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        dragFraction = frac
                        lastHapticBucket = (frac * 20).toInt()
                        haptics.tap()
                        onValueChange(frac)
                    },
                    onDragEnd = {
                        isDragging = false
                        haptics.tick()
                        onValueChangeFinished()
                    },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        dragFraction = frac
                        val bucket = (frac * 20).toInt()
                        if (bucket != lastHapticBucket) {
                            lastHapticBucket = bucket
                            haptics.tick()
                        }
                        onValueChange(frac)
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(Capsule())
                .background(trackColor)
        ) {
            if (bufferedFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(bufferedFraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(accentColor.copy(alpha = 0.25f))
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(displayFraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(accentColor)
            )
        }
    }
}

/**
 * Floating iOS Liquid Glass navigation bar with back pill, centered title, and trailing actions.
 */
@Composable
fun LiquidTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    subtitle: String? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val colors = IosTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            LiquidIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBackIos,
                contentDescription = "Back",
                onClick = onBack,
                backdrop = backdrop,
                size = 40.dp,
                iconSize = 18.dp
            )
            Spacer(Modifier.width(10.dp))
        }

        LiquidGlassSurface(
            backdrop = backdrop,
            shape = Capsule(),
            prominence = GlassProminence.Regular,
            blurRadius = 16.dp,
            refractionHeight = 8.dp,
            refractionAmount = 16.dp,
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = if (subtitle != null) 7.dp else 10.dp),
                horizontalAlignment = if (onBack != null) Alignment.CenterHorizontally else Alignment.Start
            ) {
                Text(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                    color = colors.label
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryLabel
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 8.dp),
            content = trailing
        )
    }
}

enum class MainNavTab(val label: String, val icon: ImageVector) {
    Home("Listen", Icons.Rounded.Home),
    Search("Search", Icons.Rounded.Search),
    Library("Library", Icons.Rounded.LibraryMusic),
    Downloads("Offline", Icons.Rounded.Download),
    Settings("Settings", Icons.Rounded.Settings)
}

/**
 * Floating iOS 26 Liquid Glass Mini Player hovering cleanly over the bottom bar or screen bottom.
 * Supports tap to open Now Playing, Play/Pause, Next, Queue, and horizontal swipe to skip tracks.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidMiniPlayer(
    title: String,
    artist: String,
    imageUrl: String?,
    isPlaying: Boolean,
    progressFraction: Float,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalLiquidBackdrop.current
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val scope = rememberCoroutineScope()
    val dragOffsetX = remember { Animatable(0f) }

    LiquidGlassSurface(
        backdrop = backdrop,
        shape = RoundedRectangle(26.dp),
        prominence = GlassProminence.Prominent,
        blurRadius = 22.dp,
        refractionHeight = 12.dp,
        refractionAmount = 24.dp,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = dragOffsetX.value
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            when {
                                dragOffsetX.value < -90f -> {
                                    haptics.confirm()
                                    onNext()
                                }
                                dragOffsetX.value > 90f -> {
                                    haptics.confirm()
                                    onPrev()
                                }
                            }
                            dragOffsetX.animateTo(
                                0f,
                                spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                            )
                        }
                    },
                    onDragCancel = {
                        scope.launch { dragOffsetX.animateTo(0f) }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            dragOffsetX.snapTo((dragOffsetX.value + dragAmount).coerceIn(-160f, 160f))
                        }
                    }
                )
            },
        onClick = onOpenNowPlaying
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NetworkArtwork(
                    url = imageUrl,
                    shape = RoundedRectangle(12.dp),
                    modifier = Modifier.size(44.dp),
                    contentDescription = title
                )

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "Melotune" },
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = colors.label,
                        modifier = Modifier.basicMarquee()
                    )
                    if (artist.isNotBlank()) {
                        Text(
                            text = artist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryLabel
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = colors.label,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.confirm()
                            onTogglePlayPause()
                        }
                        .padding(7.dp)
                )

                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = colors.label,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.tap()
                            onNext()
                        }
                        .padding(6.dp)
                )

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = "Queue",
                    tint = colors.secondaryLabel,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.tap()
                            onOpenQueue()
                        }
                        .padding(6.dp)
                )
            }

            // Sleek hairline progress bar nested along the lower glass edge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 4.dp)
                    .height(2.5.dp)
                    .clip(Capsule())
                    .background(colors.separator.copy(alpha = 0.5f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(colors.accent)
                )
            }
        }
    }
}

/**
 * Signature iOS 26 Floating Liquid Glass Bottom Tab Bar backed directly by
 * Kyant0/AndroidLiquidGlass `LiquidBottomTabs` + `LiquidBottomTab`.
 */
@Composable
fun LiquidFloatingTabBar(
    selectedTab: MainNavTab,
    onSelectTab: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalLiquidBackdrop.current
) {
    val colors = IosTheme.colors
    val tabs = MainNavTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)

    if (backdrop != null) {
        KyantLiquidBottomTabs(
            selectedTabIndex = { selectedIndex },
            onTabSelected = { idx -> onSelectTab(tabs[idx]) },
            backdrop = backdrop,
            tabsCount = tabs.size,
            modifier = modifier.fillMaxWidth()
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val itemColor = if (isSelected) colors.accent else colors.label.copy(alpha = 0.85f)
                KyantLiquidBottomTab(onClick = { onSelectTab(tab) }) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = itemColor,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = tab.label,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = itemColor
                    )
                }
            }
        }
        return
    }

    val haptics = LocalIosHaptics.current
    LiquidGlassSurface(
        backdrop = null,
        shape = Capsule(),
        prominence = GlassProminence.Prominent,
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val itemColor = if (isSelected) colors.accent else colors.secondaryLabel
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(Capsule())
                        .clickable {
                            haptics.tap()
                            onSelectTab(tab)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = itemColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = itemColor
                    )
                }
            }
        }
    }
}

/**
 * Authentic iOS `insetGrouped` section card with optional header & footer.
 */
@Composable
fun IosGroupedSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = IosTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        if (!header.isNullOrBlank()) {
            Text(
                text = header.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    letterSpacing = 0.6.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedRectangle(20.dp))
                .background(colors.secondaryBackground)
                .border(0.5.dp, colors.separator.copy(alpha = 0.4f), RoundedRectangle(20.dp)),
            content = content
        )
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = MaterialTheme.typography.labelSmall,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun IosGroupedRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconBackground: Color = IosTheme.colors.accent,
    titleColor: Color = IosTheme.colors.label,
    showChevron: Boolean = false,
    showDivider: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        Modifier.clickable {
                            haptics.tap()
                            onClick()
                        }
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                val badgeLum = 0.299f * iconBackground.red + 0.587f * iconBackground.green + 0.114f * iconBackground.blue
                val badgeIconTint = if (badgeLum > 0.54f) Color(0xFF0A0A0E) else Color.White
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedRectangle(8.dp))
                        .background(iconBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeIconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryLabel,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }

            if (showChevron) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.tertiaryLabel,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = if (icon != null) 60.dp else 16.dp),
                thickness = 0.5.dp,
                color = colors.separator
            )
        }
    }
}

/**
 * Floating iOS Liquid Glass Modal Sheet dialog.
 * Note: Dialog renders in a separate Android Window, so we intentionally avoid
 * cross-window RenderNode backdrop sampling and render an elevated frosted glass surface.
 */
@Composable
fun LiquidModalSheet(
    onDismiss: () -> Unit,
    backdrop: Backdrop? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = IosTheme.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        CompositionLocalProvider(LocalLiquidBackdrop provides null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                val sheetBg = if (colors.isDark) Color(0xFF1C1C20).copy(alpha = 0.92f) else Color(0xFFF7F7FA).copy(alpha = 0.95f)
                LiquidGlassSurface(
                    backdrop = null,
                    shape = RoundedRectangle(32.dp),
                    prominence = GlassProminence.Prominent,
                    tintColor = sheetBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 620.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 40.dp, height = 4.5.dp)
                                    .clip(Capsule())
                                    .background(colors.tertiaryLabel)
                            )
                        }
                        content()
                    }
                }
            }
        }
    }
}

/**
 * iOS-style frosted glass alert dialog with bold action hierarchy.
 */
@Composable
fun LiquidAlertDialog(
    title: String,
    message: String? = null,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String = "Cancel",
    isDestructive: Boolean = false,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current

    Dialog(onDismissRequest = onDismiss) {
        val cardBg = if (colors.isDark) Color(0xFF1E1E24).copy(alpha = 0.95f) else Color.White.copy(alpha = 0.96f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedRectangle(26.dp))
                .background(cardBg)
                .border(0.75.dp, colors.glassStroke, RoundedRectangle(26.dp))
                .padding(top = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.label,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            if (!message.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondaryLabel,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
            if (extraContent != null) {
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    content = extraContent
                )
            }
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable {
                            haptics.tap()
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = dismissText,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Normal),
                        color = colors.accent
                    )
                }
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .fillMaxHeight()
                        .background(colors.separator)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable {
                            if (isDestructive) haptics.reject() else haptics.confirm()
                            onConfirm()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = confirmText,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                        color = if (isDestructive) colors.destructive else colors.accent
                    )
                }
            }
        }
    }
}

/**
 * Helper scaffold that separates:
 *  - Layer 0 (`ambientBackdrop`): leaf ambient gradient behind everything (safe for in-content glass controls)
 *  - Layer 1 (`contentBackdrop`): scrollable screen content (safe for sibling floating overlay chrome)
 *  - Layer 2 (`overlay`): floating TabBar, MiniPlayer, and banners refracting Layer 1 without RenderNode cycles.
 */
@Composable
fun LiquidGlassScaffold(
    modifier: Modifier = Modifier,
    backgroundColor: Color = IosTheme.colors.background,
    overlay: @Composable BoxScope.(LayerBackdrop) -> Unit = {},
    content: @Composable BoxScope.(LayerBackdrop) -> Unit
) {
    val colors = IosTheme.colors
    val ambientBackdrop = rememberLayerBackdrop {
        drawRect(backgroundColor)
        drawContent()
    }
    val contentBackdrop = rememberLayerBackdrop {
        drawRect(backgroundColor)
        drawContent()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        // Layer 0: leaf ambient gradient (zero children -> never causes RenderNode recursion)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(ambientBackdrop)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            colors.accent.copy(alpha = if (colors.isDark) 0.14f else 0.08f),
                            backgroundColor,
                            backgroundColor
                        )
                    )
                )
        )

        // Layer 1: screen content (uses ambientBackdrop so in-content glass pills never sample themselves)
        CompositionLocalProvider(LocalLiquidBackdrop provides ambientBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(contentBackdrop),
                content = { content(ambientBackdrop) }
            )
        }

        // Layer 2: floating chrome sibling (safely refracts scrolling content from Layer 1)
        CompositionLocalProvider(LocalLiquidBackdrop provides contentBackdrop) {
            overlay(contentBackdrop)
        }
    }
}
