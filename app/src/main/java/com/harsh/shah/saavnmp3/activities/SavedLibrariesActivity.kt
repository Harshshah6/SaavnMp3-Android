package com.harsh.shah.saavnmp3.activities

import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.ui.components.SecondaryIosScaffold
import com.harsh.shah.saavnmp3.ui.player.rememberPlayerUiState
import com.harsh.shah.saavnmp3.ui.screens.LibraryScreen
import com.harsh.shah.saavnmp3.ui.theme.MelotuneIosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TvFocusHelper
import java.io.BufferedReader
import java.io.InputStreamReader

class SavedLibrariesActivity : AppCompatActivity() {

    private var refreshSignal by mutableIntStateOf(0)

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val spm = SharedPreferenceManager.getInstance(this)
                val savedLibrariesObj = spm.savedLibrariesData
                val exportMap = HashMap<String, Any?>()
                exportMap["saved_libraries"] = savedLibrariesObj

                val detailsMap = HashMap<String, String>()
                savedLibrariesObj?.lists?.forEach { lib ->
                    if (lib != null && lib.id != null) {
                        val detailJson = spm.getJson(lib.id)
                        if (!detailJson.isNullOrEmpty()) {
                            detailsMap[lib.id] = detailJson
                        }
                    }
                }
                exportMap["libraries_details"] = detailsMap

                val exportJson = Gson().toJson(exportMap)
                contentResolver.openOutputStream(uri)?.use { it.write(exportJson.toByteArray()) }
                Toast.makeText(this, "Library exported successfully", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e("SavedLibrariesActivity", "Export failed", e)
                Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.openInputStream(uri)?.use { inputStream ->
                    val importJson = BufferedReader(InputStreamReader(inputStream)).readText()
                    val gson = Gson()
                    val mapType = object : TypeToken<HashMap<String, Any?>>() {}.type
                    val importMap = gson.fromJson<HashMap<String, Any?>>(importJson, mapType)

                    val savedLibrariesJson = gson.toJson(importMap["saved_libraries"])
                    val importedSavedLibraries = gson.fromJson(savedLibrariesJson, SavedLibraries::class.java)

                    val detailsJson = gson.toJson(importMap["libraries_details"])
                    val detailsType = object : TypeToken<HashMap<String, String>>() {}.type
                    val importedDetails = gson.fromJson<HashMap<String, String>>(detailsJson, detailsType)

                    val spm = SharedPreferenceManager.getInstance(this)
                    val currentSaved = spm.savedLibrariesData ?: SavedLibraries(ArrayList())
                    val currentLists = currentSaved.lists ?: ArrayList()

                    importedSavedLibraries?.lists?.forEach { importedLib ->
                        if (importedLib != null && importedLib.id != null) {
                            if (currentLists.none { it?.id == importedLib.id }) {
                                currentLists.add(importedLib)
                            }
                            val detailJson = importedDetails?.get(importedLib.id)
                            if (!detailJson.isNullOrEmpty()) {
                                spm.putJson(importedLib.id, detailJson)
                            }
                        }
                    }
                    spm.savedLibrariesData = SavedLibraries(currentLists)
                    refreshSignal++
                    Toast.makeText(this, "Library imported successfully", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e("SavedLibrariesActivity", "Import failed", e)
                Toast.makeText(this, "Import failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            MelotuneIosTheme {
                val context = LocalContext.current
                val isTv = remember { TvFocusHelper.isTvDevice(context) }
                val playerState = rememberPlayerUiState()
                val bottomPad = if (playerState.hasActiveTrack && !isTv) 100.dp else 28.dp

                SecondaryIosScaffold {
                    LibraryScreen(
                        bottomPadding = bottomPad,
                        onImportLibrary = { importLauncher.launch(arrayOf("application/json")) },
                        onExportLibrary = { exportLauncher.launch("melotune_library.json") },
                        onBack = { finish() },
                        refreshSignal = refreshSignal
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSignal++
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (TvFocusHelper.isTvDevice(this) &&
            TvFocusHelper.handleMediaKeyEvent(event, MusicPlayerManager.player)
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
