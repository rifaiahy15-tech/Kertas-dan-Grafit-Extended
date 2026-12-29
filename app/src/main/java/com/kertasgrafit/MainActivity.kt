package com.kertasgrafit

import android.app.Activity
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kertasgrafit.gl.GlBookSceneView
import com.kertasgrafit.ui.BookPickerBottomSheet
import com.kertasgrafit.ui.KertasGrafitHud
import com.kertasgrafit.ui.MainViewModel
import com.kertasgrafit.ui.theme.KertasGrafitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            KertasGrafitTheme {
                NativeKertasGrafitScreen()
            }
        }
    }
}

@Composable
private fun NativeKertasGrafitScreen(
    vm: MainViewModel = viewModel()
) {
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val sceneReady by vm.sceneReady.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = LocalContext.current as? Activity

    BackHandler(enabled = true) {
        when {
            uiState.showBookPicker -> vm.closeBookPicker()
            uiState.showToolPopover || uiState.showCamPopover -> vm.dismissPopovers()
            uiState.zenMode -> vm.toggleZenMode()
            else -> activity?.moveTaskToBack(true)
        }
    }

    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> vm.onResume()
                Lifecycle.Event.ON_PAUSE -> vm.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF16120E))
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .testTag("native_gl_scene"),
            factory = { context ->
                GlBookSceneView(
                    context = context,
                    soundEngine = vm.soundEngine,
                    onUiStateChanged = vm::updateStateFromRenderer,
                    onToast = vm::showToast,
                    onSceneReady = vm::markSceneReady
                ).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    vm.attachSceneView(this)
                }
            },
            onRelease = { view ->
                vm.detachSceneView(view)
                view.releaseResources()
            }
        )

        KertasGrafitHud(
            state = uiState,
            vm = vm
        )

        AnimatedVisibility(
            visible = !sceneReady,
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF16120E)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    if (uiState.showBookPicker) {
        BookPickerBottomSheet(
            selectedBook = uiState.bookType.id,
            selectedPaper = uiState.paperType.id,
            selectedTone = uiState.paperTone.id,
            onSelectBook = vm::selectBook,
            onSelectPaper = vm::selectPaper,
            onSelectTone = vm::selectTone,
            onDismiss = vm::closeBookPicker
        )
    }
}
