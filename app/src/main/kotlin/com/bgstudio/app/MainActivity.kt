package com.bgstudio.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bgstudio.app.domain.WallpaperPreset
import com.bgstudio.app.ui.editor.EditorScreen
import com.bgstudio.app.ui.editor.EditorViewModel
import com.bgstudio.app.ui.home.HomeScreen
import com.bgstudio.app.ui.theme.BGStudioTheme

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
                var pendingPreset by remember { mutableStateOf<WallpaperPreset?>(null) }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        editorViewModel.loadImage(uri, initialPreset = pendingPreset)
                    }
                    pendingPreset = null
                }

                val isInEditor = state.isLoadingImage || state.originalBitmap != null

                BackHandler(enabled = isInEditor) {
                    editorViewModel.closeEditor()
                }

                Crossfade(targetState = isInEditor, label = "root_screen") { inEditor ->
                    if (inEditor) {
                        EditorScreen(
                            viewModel = editorViewModel,
                            onBack = { editorViewModel.closeEditor() }
                        )
                    } else {
                        HomeScreen(
                            onPickImage = {
                                pendingPreset = null
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onPickImageWithPreset = { preset ->
                                pendingPreset = preset
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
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
