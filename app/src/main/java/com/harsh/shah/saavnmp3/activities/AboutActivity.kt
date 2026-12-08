package com.harsh.shah.saavnmp3.activities

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.BuildConfig
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.model.aboutus.Contributors
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.network.utility.RequestNetworkController
import com.harsh.shah.saavnmp3.ui.components.GlassProminence
import com.harsh.shah.saavnmp3.ui.components.IosGroupedRow
import com.harsh.shah.saavnmp3.ui.components.IosGroupedSection
import com.harsh.shah.saavnmp3.ui.components.LiquidGlassSurface
import com.harsh.shah.saavnmp3.ui.components.LiquidIconButton
import com.harsh.shah.saavnmp3.ui.components.LiquidPillButton
import com.harsh.shah.saavnmp3.ui.components.LocalLiquidBackdrop
import com.harsh.shah.saavnmp3.ui.components.NetworkArtwork
import com.harsh.shah.saavnmp3.ui.components.SecondaryIosScaffold
import com.harsh.shah.saavnmp3.ui.player.rememberPlayerUiState
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.ui.theme.MelotuneIosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TvFocusHelper
import com.harsh.shah.saavnmp3.utils.UpdateUtil
import com.harsh.shah.saavnmp3.utils.withUtmParameters
import com.kyant.shapes.RoundedRectangle

class AboutActivity : AppCompatActivity() {

    private val contributorsList = mutableStateListOf<Contributors.Contributor>()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        fetchContributors()

        setContent {
            MelotuneIosTheme {
                AboutScreen()
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (TvFocusHelper.isTvDevice(this) &&
            TvFocusHelper.handleMediaKeyEvent(event, MusicPlayerManager.player)
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun fetchContributors() {
        RequestNetwork(this).startRequestNetwork(
            RequestNetworkController.GET,
            "https://androsketchui.vercel.app/api/github/harshshah6/saavnmp3-android/contributors",
            "",
            object : RequestNetwork.RequestListener {
                override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                    val parsed = runCatching { Gson().fromJson(response, Contributors::class.java) }.getOrNull()
                    parsed?.contributors?.filterNotNull()?.let {
                        contributorsList.clear()
                        contributorsList.addAll(it)
                    }
                }

                override fun onErrorResponse(tag: String?, message: String?) {}
            }
        )
    }

    private fun openUrl(url: String?) {
        if (url.isNullOrBlank()) return
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }

    @Composable
    private fun AboutScreen() {
        val context = LocalContext.current
        val colors = IosTheme.colors
        val isTv = remember { TvFocusHelper.isTvDevice(context) }
        val playerState = rememberPlayerUiState()
        val bottomPad = if (playerState.hasActiveTrack && !isTv) 104.dp else 28.dp

        SecondaryIosScaffold {
            val backdrop = LocalLiquidBackdrop.current
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPad)
            ) {
                item(key = "about_hdr") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBackIos,
                            contentDescription = "Back",
                            onClick = { finish() },
                            backdrop = backdrop
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("About", style = MaterialTheme.typography.displayLarge, color = colors.label)
                    }
                }

                // App Identity Liquid Glass Card
                item(key = "app_card") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        LiquidGlassSurface(
                            backdrop = backdrop,
                            shape = RoundedRectangle(26.dp),
                            prominence = GlassProminence.Prominent,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(RoundedRectangle(20.dp))
                                        .background(colors.accentSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(R.drawable.ic_launcher_foreground),
                                        contentDescription = "Melotune",
                                        modifier = Modifier.size(64.dp)
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = "Melotune",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = colors.label
                                )
                                Text(
                                    text = "Version ${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.secondaryLabel
                                )
                                Spacer(Modifier.height(14.dp))
                                LiquidPillButton(
                                    onClick = {
                                        Toast.makeText(context, "Checking for updates...", Toast.LENGTH_SHORT).show()
                                        UpdateUtil.checkForUpdates(this@AboutActivity, true)
                                    },
                                    backdrop = backdrop,
                                    tint = colors.accent,
                                    height = 38.dp
                                ) {
                                    Icon(Icons.Rounded.NewReleases, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Check for Updates", style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = colors.onAccent)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                // Community & Links
                item(key = "links") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        IosGroupedSection(header = "Community & Source") {
                            IosGroupedRow(
                                title = "Source Code",
                                subtitle = "github.com/harshshah6/SaavnMp3-Android",
                                icon = Icons.Rounded.Code,
                                iconBackground = Color(0xFF1C1C1E),
                                showChevron = true,
                                onClick = {
                                    openUrl("https://github.com/harshshah6/SaavnMp3-Android".withUtmParameters("about", "source_code"))
                                }
                            )
                            IosGroupedRow(
                                title = "Website",
                                subtitle = "melotune-web",
                                icon = Icons.Rounded.Language,
                                iconBackground = Color(0xFF007AFF),
                                showChevron = true,
                                onClick = {
                                    openUrl("https://harshshah6.github.io/melotune-web/".withUtmParameters("about", "website"))
                                }
                            )
                            IosGroupedRow(
                                title = "Telegram Channel",
                                subtitle = "@mel0tune",
                                icon = Icons.AutoMirrored.Rounded.Send,
                                iconBackground = Color(0xFF32ADE6),
                                showChevron = true,
                                onClick = { openUrl("https://t.me/mel0tune") }
                            )
                            IosGroupedRow(
                                title = "Instagram",
                                subtitle = "@harsh_.s._shah",
                                icon = Icons.Rounded.PhotoCamera,
                                iconBackground = Color(0xFFFF2D55),
                                showChevron = true,
                                onClick = { openUrl("https://www.instagram.com/harsh_.s._shah/") }
                            )
                            IosGroupedRow(
                                title = "Email Developer",
                                subtitle = "harshsandeep23@gmail.com",
                                icon = Icons.Rounded.Email,
                                iconBackground = Color(0xFF30D158),
                                showChevron = true,
                                onClick = { openUrl("mailto:harshsandeep23@gmail.com") }
                            )
                            IosGroupedRow(
                                title = "Star on GitHub",
                                icon = Icons.Rounded.Star,
                                iconBackground = Color(0xFFFF9500),
                                showChevron = true,
                                showDivider = false,
                                onClick = {
                                    openUrl("https://github.com/harshshah6/SaavnMp3-Android".withUtmParameters("about", "rate"))
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }

                // Contributors
                if (contributorsList.isNotEmpty()) {
                    item(key = "contributors") {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            IosGroupedSection(header = "Contributors") {
                                contributorsList.forEachIndexed { idx, contributor ->
                                    IosGroupedRow(
                                        title = contributor.login.orEmpty(),
                                        showChevron = true,
                                        showDivider = idx < contributorsList.lastIndex,
                                        trailing = {
                                            NetworkArtwork(
                                                url = contributor.avatar_url,
                                                shape = CircleShape,
                                                modifier = Modifier.size(34.dp)
                                            )
                                        },
                                        onClick = {
                                            openUrl(contributor.html_url?.withUtmParameters("about", "contributor"))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
