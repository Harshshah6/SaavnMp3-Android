package com.harsh.shah.saavnmp3.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Apple Music iOS-style squircle media card for Songs, Albums, Charts, and Playlists.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosMediaCard(
    title: String,
    subtitle: String,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 152.dp,
    cornerRadius: Dp = 18.dp,
    badgeText: String? = null,
    onLongClick: (() -> Unit)? = null
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "card_scale"
    )
    val isShimmer = title == "<shimmer>"

    Column(
        modifier = modifier
            .width(width)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (!isShimmer) {
                        haptics.tap()
                        onClick()
                    }
                },
                onLongClick = {
                    if (!isShimmer && onLongClick != null) {
                        haptics.longPress()
                        onLongClick()
                    }
                }
            )
    ) {
        Box(modifier = Modifier.size(width)) {
            NetworkArtwork(
                url = imageUrl,
                shape = RoundedRectangle(cornerRadius),
                isShimmering = isShimmer,
                modifier = Modifier
                    .size(width)
                    .border(0.5.dp, colors.separator.copy(alpha = 0.5f), RoundedRectangle(cornerRadius))
            )
            if (!isShimmer && !badgeText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(Capsule())
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (isShimmer) {
            IosShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .height(14.dp)
                    .clip(Capsule())
            )
            Spacer(Modifier.height(4.dp))
            IosShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(0.52f)
                    .height(11.dp)
                    .clip(Capsule())
            )
        } else {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.label
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondaryLabel
                )
            }
        }
    }
}

/**
 * Large featured Apple Music editorial-style spotlight card for Trending / Charts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosFeaturedCard(
    eyebrow: String,
    title: String,
    subtitle: String,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 276.dp,
    height: Dp = 178.dp
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "feat_scale"
    )
    val isShimmer = title == "<shimmer>"

    Column(
        modifier = modifier
            .width(width)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (!isShimmer) {
                        haptics.tap()
                        onClick()
                    }
                }
            )
    ) {
        Text(
            text = eyebrow.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                letterSpacing = 0.7.sp,
                fontWeight = FontWeight.Bold
            ),
            color = colors.accent
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (isShimmer) " " else title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
            color = colors.label
        )
        Text(
            text = if (isShimmer) " " else subtitle.ifBlank { "Featured Collection" },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
            color = colors.secondaryLabel
        )
        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .width(width)
                .height(height)
                .clip(RoundedRectangle(20.dp))
                .border(0.6.dp, colors.separator.copy(alpha = 0.5f), RoundedRectangle(20.dp))
        ) {
            NetworkArtwork(
                url = imageUrl,
                shape = RoundedRectangle(20.dp),
                isShimmering = isShimmer,
                modifier = Modifier.matchParentSize()
            )
            if (!isShimmer) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.52f)),
                                startY = 180f
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Circular iOS Artist Avatar card.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosArtistCircleCard(
    name: String,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 104.dp
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "artist_scale"
    )
    val isShimmer = name == "<shimmer>"

    Column(
        modifier = modifier
            .width(size + 12.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (!isShimmer) {
                        haptics.tap()
                        onClick()
                    }
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NetworkArtwork(
            url = imageUrl,
            shape = CircleShape,
            isShimmering = isShimmer,
            modifier = Modifier
                .size(size)
                .border(0.6.dp, colors.separator.copy(alpha = 0.5f), CircleShape)
        )
        Spacer(Modifier.height(7.dp))
        if (isShimmer) {
            IosShimmerBox(
                modifier = Modifier
                    .width(72.dp)
                    .height(12.dp)
                    .clip(Capsule())
            )
        } else {
            Text(
                text = name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = colors.label
            )
        }
    }
}

/**
 * iOS Section Header with bold SF-style title, optional subtitle, and chevron.
 */
@Composable
fun IosSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 21.sp),
                color = colors.label
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondaryLabel
                )
            }
        }
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            LiquidPillButton(
                onClick = {
                    haptics.tap()
                    onActionClick()
                },
                height = 30.dp,
                horizontalPadding = 12.dp
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent
                )
            }
        }
    }
}

/**
 * Interactive iOS Track Row supporting tap-to-play, optional swipe-right-to-queue
 * with haptic threshold, and long-press / overflow action sheet for Play Next & Add to Queue.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosTrackRow(
    title: String,
    subtitle: String,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trackIdForQueue: String? = null,
    bitmapOverride: Bitmap? = null,
    trackNumber: Int? = null,
    isActive: Boolean = false,
    trailingBadge: String? = null,
    onMoreClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val scope = rememberCoroutineScope()
    val isShimmer = title == "<shimmer>"

    var showContextSheet by remember { mutableStateOf(false) }
    val swipeOffsetX = remember { Animatable(0f) }
    var triggeredSwipeHaptic by remember { mutableStateOf(false) }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffsetX.value.roundToInt(), 0) }
                .clip(RoundedRectangle(16.dp))
                .background(if (isActive) colors.accentSoft else Color.Transparent)
                .combinedClickable(
                    onClick = {
                        if (!isShimmer) {
                            haptics.tap()
                            onClick()
                        }
                    },
                    onLongClick = {
                        if (!isShimmer && (!trackIdForQueue.isNullOrBlank() || onMoreClick != null)) {
                            haptics.longPress()
                            if (onMoreClick != null) onMoreClick() else showContextSheet = true
                        }
                    }
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trackNumber != null && !isShimmer) {
                Text(
                    text = trackNumber.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isActive) colors.accent else colors.secondaryLabel,
                    modifier = Modifier.width(26.dp),
                    textAlign = TextAlign.Center
                )
            }

            NetworkArtwork(
                url = imageUrl,
                bitmapOverride = bitmapOverride,
                shape = RoundedRectangle(11.dp),
                isShimmering = isShimmer,
                modifier = Modifier.size(50.dp)
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                if (isShimmer) {
                    IosShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(14.dp)
                            .clip(Capsule())
                    )
                    Spacer(Modifier.height(5.dp))
                    IosShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(11.dp)
                            .clip(Capsule())
                    )
                } else {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (isActive) colors.accent else colors.label
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryLabel
                        )
                    }
                }
            }

            if (!isShimmer && !trailingBadge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(Capsule())
                        .background(colors.tertiaryBackground)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = trailingBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryLabel
                    )
                }
                Spacer(Modifier.width(4.dp))
            }

            if (!isShimmer && (!trackIdForQueue.isNullOrBlank() || onMoreClick != null)) {
                IconButton(
                    onClick = {
                        haptics.tap()
                        if (onMoreClick != null) onMoreClick() else showContextSheet = true
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Options",
                        tint = colors.secondaryLabel,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (!isShimmer && !trackIdForQueue.isNullOrBlank()) {
        Box(modifier = modifier.fillMaxWidth()) {
            if (swipeOffsetX.value > 12f) {
                Row(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedRectangle(16.dp))
                        .background(colors.accent.copy(alpha = 0.22f))
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Queue",
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Add to Queue",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accent
                    )
                }
            }
            Box(
                modifier = Modifier.pointerInput(trackIdForQueue) {
                    detectHorizontalDragGestures(
                        onDragStart = { triggeredSwipeHaptic = false },
                        onDragEnd = {
                            scope.launch {
                                if (swipeOffsetX.value > 140f) {
                                    haptics.confirm()
                                    MusicPlayerManager.addToQueue(trackIdForQueue)
                                    Toast.makeText(context, "Added to queue", Toast.LENGTH_SHORT).show()
                                }
                                swipeOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                            }
                        },
                        onDragCancel = {
                            scope.launch { swipeOffsetX.animateTo(0f) }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (swipeOffsetX.value > 0f || dragAmount > 0f) {
                                change.consume()
                                scope.launch {
                                    val next = (swipeOffsetX.value + dragAmount).coerceIn(0f, 220f)
                                    if (!triggeredSwipeHaptic && next > 140f) {
                                        triggeredSwipeHaptic = true
                                        haptics.tick()
                                    }
                                    swipeOffsetX.snapTo(next)
                                }
                            }
                        }
                    )
                }
            ) {
                rowContent()
            }
        }
    } else {
        Box(modifier = modifier.fillMaxWidth()) {
            rowContent()
        }
    }

    if (showContextSheet && !trackIdForQueue.isNullOrBlank()) {
        LiquidModalSheet(onDismiss = { showContextSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NetworkArtwork(
                        url = imageUrl,
                        shape = RoundedRectangle(12.dp),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.label
                        )
                        Text(
                            text = subtitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryLabel
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                IosGroupedSection {
                    IosGroupedRow(
                        title = "Play Next",
                        subtitle = "Insert right after current track",
                        icon = Icons.Rounded.QueuePlayNext,
                        iconBackground = colors.accent,
                        onClick = {
                            MusicPlayerManager.playNext(trackIdForQueue)
                            Toast.makeText(context, "Playing next: $title", Toast.LENGTH_SHORT).show()
                            showContextSheet = false
                        }
                    )
                    IosGroupedRow(
                        title = "Add to Queue",
                        subtitle = "Append to end of playing queue",
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        iconBackground = Color(0xFF5E5CE6),
                        showDivider = false,
                        onClick = {
                            MusicPlayerManager.addToQueue(trackIdForQueue)
                            Toast.makeText(context, "Added to queue: $title", Toast.LENGTH_SHORT).show()
                            showContextSheet = false
                        }
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
