package com.bgstudio.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bgstudio.app.domain.WallpaperPreset
import com.bgstudio.app.ui.about.AboutScreen
import com.bgstudio.app.ui.editor.EditorScreen
import com.bgstudio.app.ui.editor.EditorViewModel
import com.bgstudio.app.ui.home.HomeScreen
import com.bgstudio.app.ui.projects.ProjectsScreen
import com.bgstudio.app.ui.theme.BGStudioTheme

private enum class RootDestination {
    HOME,
    PROJECTS,
    ABOUT,
    EDITOR
}

class MainActivity : ComponentActivity() {
    private val editorViewModel: EditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        handleIncomingShareIntent(intent)

        setContent {
            BGStudioTheme {
                val state by editorViewModel.uiState.collectAsStateWithLifecycle()
                val historyEntries by editorViewModel.historyEntries.collectAsStateWithLifecycle()
                var pendingPreset by remember { mutableStateOf<WallpaperPreset?>(null) }
                var showAllProjects by remember { mutableStateOf(false) }
                var showAbout by remember { mutableStateOf(false) }
                val homeSnackbarHostState = remember { SnackbarHostState() }

                val imagePickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    val data = result.data
                    val pickedUri: Uri? = if (result.resultCode == Activity.RESULT_OK && data != null) {
                        data.data ?: data.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                    } else {
                        null
                    }
                    Log.d("BGStudioMain", "Picker resultCode=${result.resultCode}, uri=$pickedUri")
                    if (pickedUri != null) {
                        editorViewModel.loadImage(pickedUri, initialPreset = pendingPreset)
                    }
                    pendingPreset = null
                }

                fun launchImagePicker(preset: WallpaperPreset?) {
                    pendingPreset = preset
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        type = "image/*"
                        addCategory(Intent.CATEGORY_OPENABLE)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    imagePickerLauncher.launch(Intent.createChooser(intent, "选择动漫图片"))
                }

                val isInEditor = state.isLoadingImage || state.originalBitmap != null
                val destination = when {
                    isInEditor -> RootDestination.EDITOR
                    showAbout -> RootDestination.ABOUT
                    showAllProjects -> RootDestination.PROJECTS
                    else -> RootDestination.HOME
                }

                LaunchedEffect(state.snackbarMessage, isInEditor) {
                    val msg = state.snackbarMessage
                    if (!isInEditor && msg != null) {
                        homeSnackbarHostState.showSnackbar(msg)
                        editorViewModel.consumeSnackbar()
                    }
                }

                BackHandler(enabled = destination != RootDestination.HOME) {
                    when (destination) {
                        RootDestination.EDITOR -> editorViewModel.closeEditor()
                        RootDestination.ABOUT -> showAbout = false
                        RootDestination.PROJECTS -> showAllProjects = false
                        RootDestination.HOME -> Unit
                    }
                }

                Crossfade(targetState = destination, label = "root_screen") { dest ->
                    when (dest) {
                        RootDestination.EDITOR -> EditorScreen(
                            viewModel = editorViewModel,
                            onBack = { editorViewModel.closeEditor() }
                        )
                        RootDestination.ABOUT -> AboutScreen(
                            onBack = { showAbout = false }
                        )
                        RootDestination.PROJECTS -> ProjectsScreen(
                            projects = historyEntries,
                            onBack = { showAllProjects = false },
                            onCreateNew = { launchImagePicker(null) },
                            onOpenProject = { entry -> editorViewModel.loadFromHistory(entry) },
                            onRenameProject = { entry, newName ->
                                editorViewModel.renameHistoryEntry(entry, newName)
                            },
                            onTogglePin = { entry -> editorViewModel.togglePinHistoryEntry(entry) },
                            onDuplicateProject = { entry -> editorViewModel.duplicateHistoryEntry(entry) },
                            onDeleteProject = { entry -> editorViewModel.deleteHistoryEntry(entry) }
                        )
                        RootDestination.HOME -> Box(modifier = Modifier.fillMaxSize()) {
                            HomeScreen(
                                historyEntries = historyEntries,
                                onPickImage = { launchImagePicker(null) },
                                onPickImageWithPreset = { preset -> launchImagePicker(preset) },
                                onOpenHistory = { entry -> editorViewModel.loadFromHistory(entry) },
                                onDeleteHistory = { entry -> editorViewModel.deleteHistoryEntry(entry) },
                                onOpenAllProjects = { showAllProjects = true },
                                onOpenAbout = { showAbout = true }
                            )
                            SnackbarHost(
                                hostState = homeSnackbarHostState,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val sharedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (sharedUri != null) {
                editorViewModel.loadImage(sharedUri)
            }
        }
    }
}
