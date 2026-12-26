package com.harsh.shah.saavnmp3.cast

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.harsh.shah.saavnmp3.R

/**
 * Edge-to-edge iOS-styled Cast Device Picker & Remote Control Bottom Sheet
 * supporting both Chromecast (Cast v2) and UPnP / DLNA MediaRenderers.
 */
object CastDeviceSheetHelper {

    private fun makeTonalBg(context: Context, density: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(ContextCompat.getColor(context, R.color.surfaceContainerHigh))
            cornerRadius = 14f * density
        }
    }

    private fun extendToBottomEdge(dialog: BottomSheetDialog) {
        dialog.setOnShowListener {
            dialog.window?.let { win ->
                WindowCompat.setDecorFitsSystemWindows(win, false)
                win.navigationBarColor = Color.TRANSPARENT
            }
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet) ?: return@setOnShowListener
            sheet.setBackgroundResource(R.drawable.bottom_sheet_background)
            ViewCompat.setOnApplyWindowInsetsListener(sheet) { v, insets ->
                val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
                v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, navBottom)
                insets
            }
        }
    }

    fun show(context: Context) {
        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }

        val sheet = BottomSheetDialog(context, R.style.MyBottomSheetDialogTheme)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bottom_sheet_background)
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }

        val handle = View(context).apply {
            setBackgroundResource(R.drawable.m3_bottom_sheet_drag_handle)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(14)
            }
        }
        root.addView(handle)

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        val titleTv = TextView(context).apply {
            text = "Cast to Device"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.textMain))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val scanSpinner = ProgressBar(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply {
                marginEnd = dp(10)
            }
        }
        val rescanTv = TextView(context).apply {
            text = "Rescan"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.green))
            setPadding(dp(8), dp(4), dp(4), dp(4))
            setOnClickListener {
                CastManager.startDiscovery(context)
            }
        }
        headerRow.addView(titleTv)
        headerRow.addView(scanSpinner)
        headerRow.addView(rescanTv)
        root.addView(headerRow)

        val statusBanner = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeTonalBg(context, density)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val statusSpinner = ProgressBar(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(10) }
        }
        val statusText = TextView(context).apply {
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.textMain))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        statusBanner.addView(statusSpinner)
        statusBanner.addView(statusText)
        root.addView(statusBanner)

        val activeCardContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        root.addView(activeCardContainer)

        val devicesListContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(devicesListContainer)

        val emptyTv = TextView(context).apply {
            text = "Searching for Chromecast & UPnP / DLNA speakers or TVs on your Wi-Fi network…"
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.textSec))
            setPadding(dp(4), dp(8), dp(4), dp(12))
        }
        root.addView(emptyTv)

        val eqNoteTv = TextView(context).apply {
            text = "Note: Equalizer & Bass Boost apply to phone playback only; casted devices stream audio directly."
            textSize = 11.5f
            setTextColor(ContextCompat.getColor(context, R.color.textSec))
            setPadding(dp(4), dp(6), dp(4), dp(2))
        }
        root.addView(eqNoteTv)

        fun renderActiveSession(device: CastDevice?, isPlaying: Boolean) {
            activeCardContainer.removeAllViews()
            if (device == null) {
                activeCardContainer.visibility = View.GONE
                return
            }
            activeCardContainer.visibility = View.VISIBLE
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = makeTonalBg(context, density)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
            val topRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topRow.addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_cast_connected_24)
                imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.green))
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(10) }
            })
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(context).apply {
                text = "Casting to ${device.name}"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.textMain))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            col.addView(TextView(context).apply {
                val badge = if (device.type == CastProtocolType.CHROMECAST) "Chromecast" else "UPnP / DLNA"
                text = "$badge • ${device.host}"
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.textSec))
            })
            topRow.addView(col)
            card.addView(topRow)

            // Bento 2-column remote controls: Play/Pause | Disconnect
            val controlsRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            }
            val playPauseBtn = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                background = makeTonalBg(context, density)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(5)
                }
                setOnClickListener { CastManager.togglePlayPause() }
            }
            playPauseBtn.addView(ImageView(context).apply {
                setImageResource(if (isPlaying) R.drawable.baseline_pause_24 else R.drawable.play_arrow_24px)
                imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.textMain))
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(6) }
            })
            playPauseBtn.addView(TextView(context).apply {
                text = if (isPlaying) "Pause" else "Play"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.textMain))
            })

            val stopBtn = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                background = makeTonalBg(context, density)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(5)
                }
                setOnClickListener {
                    CastManager.disconnect()
                    sheet.dismiss()
                }
            }
            stopBtn.addView(ImageView(context).apply {
                setImageResource(R.drawable.round_close_24)
                imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.red))
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(6) }
            })
            stopBtn.addView(TextView(context).apply {
                text = "Disconnect"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.red))
            })

            controlsRow.addView(playPauseBtn)
            controlsRow.addView(stopBtn)
            card.addView(controlsRow)
            activeCardContainer.addView(card)
        }

        var currentDevicesCache = emptyList<CastDevice>()

        fun renderDevices(devices: List<CastDevice>, scanning: Boolean) {
            currentDevicesCache = devices
            scanSpinner.visibility = if (scanning) View.VISIBLE else View.GONE
            devicesListContainer.removeAllViews()
            if (devices.isEmpty()) {
                emptyTv.visibility = View.VISIBLE
                emptyTv.text = if (scanning) {
                    "Searching for Chromecast & UPnP / DLNA speakers or TVs on your Wi-Fi network…"
                } else {
                    "No Chromecast or UPnP / DLNA devices found on this Wi-Fi network. Tap Rescan to try again."
                }
                return
            }
            emptyTv.visibility = View.GONE
            for (dev in devices) {
                val isConnected = CastManager.connectedDevice?.id == dev.id
                val isConnectingThis = CastManager.connectionState == CastManager.CastConnectionState.CONNECTING &&
                    CastManager.connectingDevice?.id == dev.id
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = makeTonalBg(context, density)
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(8) }
                    setOnClickListener {
                        if (CastManager.connectionState == CastManager.CastConnectionState.CONNECTING) return@setOnClickListener
                        CastManager.connectAndCastCurrentTrack(context, dev) { ok ->
                            if (ok) {
                                Toast.makeText(context, "Casting to ${dev.name}", Toast.LENGTH_SHORT).show()
                                sheet.dismiss()
                            }
                        }
                    }
                }
                row.addView(ImageView(context).apply {
                    setImageResource(if (isConnected) R.drawable.ic_cast_connected_24 else R.drawable.ic_cast_24)
                    imageTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, if (isConnected) R.color.green else R.color.textMain)
                    )
                    layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(12) }
                })
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                col.addView(TextView(context).apply {
                    text = dev.name
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(context, R.color.textMain))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                val badge = if (dev.type == CastProtocolType.CHROMECAST) "Chromecast" else "UPnP / DLNA"
                col.addView(TextView(context).apply {
                    text = when {
                        isConnectingThis -> "Connecting…"
                        isConnected -> "Connected • $badge"
                        else -> "$badge • ${dev.model}"
                    }
                    textSize = 12f
                    setTextColor(
                        ContextCompat.getColor(
                            context,
                            if (isConnected || isConnectingThis) R.color.green else R.color.textSec
                        )
                    )
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                row.addView(col)
                if (isConnectingThis) {
                    row.addView(ProgressBar(context).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
                    })
                }
                devicesListContainer.addView(row)
            }
        }

        val listener = object : CastManager.CastStateListener {
            override fun onCastDevicesUpdated(devices: List<CastDevice>, scanning: Boolean) {
                renderDevices(devices, scanning)
            }

            override fun onCastSessionChanged(connectedDevice: CastDevice?, isRemotePlaying: Boolean) {
                renderActiveSession(connectedDevice, isRemotePlaying)
            }

            override fun onCastConnectionStateChanged(
                state: CastManager.CastConnectionState,
                targetDevice: CastDevice?,
                errorMessage: String?
            ) {
                when (state) {
                    CastManager.CastConnectionState.CONNECTING -> {
                        statusBanner.visibility = View.VISIBLE
                        statusSpinner.visibility = View.VISIBLE
                        statusText.text = "Connecting to ${targetDevice?.name ?: "device"}…"
                        statusText.setTextColor(ContextCompat.getColor(context, R.color.textMain))
                    }
                    CastManager.CastConnectionState.FAILED -> {
                        statusBanner.visibility = View.VISIBLE
                        statusSpinner.visibility = View.GONE
                        statusText.text = errorMessage ?: "Failed to connect to ${targetDevice?.name ?: "device"}."
                        statusText.setTextColor(ContextCompat.getColor(context, R.color.red))
                    }
                    CastManager.CastConnectionState.CONNECTED,
                    CastManager.CastConnectionState.IDLE -> {
                        statusBanner.visibility = View.GONE
                    }
                }
                renderDevices(currentDevicesCache, CastManager.isScanning)
            }
        }

        sheet.setContentView(root)
        extendToBottomEdge(sheet)
        sheet.setOnDismissListener {
            CastManager.removeListener(listener)
            CastManager.stopDiscovery()
        }
        CastManager.addListener(listener)
        CastManager.startDiscovery(context)
        sheet.show()
    }
}
