package com.harsh.shah.saavnmp3.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.kyant.shapes.RoundedRectangle

/**
 * Loads an image URL or local Bitmap via Glide (sharing Melotune's existing cache)
 * and renders an Apple-smooth shimmer or clean placeholder while loading.
 */
@Composable
fun NetworkArtwork(
    url: String?,
    modifier: Modifier = Modifier,
    bitmapOverride: Bitmap? = null,
    shape: Shape = RoundedRectangle(14.dp),
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null,
    isShimmering: Boolean = false
) {
    val context = LocalContext.current
    val colors = IosTheme.colors

    var loadedBitmap by remember(url, bitmapOverride) {
        mutableStateOf(bitmapOverride?.asImageBitmap())
    }

    if (bitmapOverride == null && !url.isNullOrBlank() && url != "<shimmer>") {
        DisposableEffect(url) {
            var active = true
            val target = object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    if (active) {
                        loadedBitmap = resource.asImageBitmap()
                    }
                }

                override fun onLoadCleared(placeholder: Drawable?) {
                    if (active) {
                        loadedBitmap = null
                    }
                }

                override fun onLoadFailed(errorDrawable: Drawable?) {
                    if (active) {
                        loadedBitmap = null
                    }
                }
            }
            val requestManager = Glide.with(context.applicationContext)
            requestManager.asBitmap().load(url).into(target)

            onDispose {
                active = false
                try {
                    requestManager.clear(target)
                } catch (_: Exception) {
                }
            }
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.tertiaryBackground),
        contentAlignment = Alignment.Center
    ) {
        val bmp = loadedBitmap
        if (isShimmering || url == "<shimmer>") {
            IosShimmerBox(modifier = Modifier.fillMaxSize())
        } else if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = contentDescription,
                tint = colors.tertiaryLabel,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun IosShimmerBox(modifier: Modifier = Modifier) {
    val colors = IosTheme.colors
    val transition = rememberInfiniteTransition(label = "ios_shimmer")
    val shift by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    val base = if (colors.isDark) Color(0xFF1F1F24) else Color(0xFFE4E4EA)
    val highlight = if (colors.isDark) Color(0xFF2E2E36) else Color(0xFFF4F4F8)
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colors = listOf(base, highlight, base),
                start = Offset(shift, 0f),
                end = Offset(shift + 320f, 320f)
            )
        )
    )
}
