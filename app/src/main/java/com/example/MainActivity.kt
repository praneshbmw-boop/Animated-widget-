package com.example

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.gl.VillageGlSurfaceView
import com.example.ui.VillageViewModel
import com.example.ui.components.VillageHudOverlay
import com.example.ui.theme.VillageWidgetTheme
import com.example.widget.VillageAppWidgetProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VillageWidgetTheme {
                VillageScreen()
            }
        }
    }
}

@Composable
fun VillageScreen(
    viewModel: VillageViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var parallaxX by remember { mutableFloatStateOf(0f) }
    var parallaxY by remember { mutableFloatStateOf(0f) }
    var showPinFallbackDialog by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshWeather(hasLocationPermission = granted)
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.refreshWeather(hasLocationPermission = true)
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    val glView = remember {
        VillageGlSurfaceView(
            context = context,
            onEntityTapped = { msg -> viewModel.onSceneEntityTapped(msg) },
            onPointerParallax = { nx, ny ->
                parallaxX = nx
                parallaxY = ny
            }
        )
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(
        uiState.environment.nightFactor,
        uiState.environment.precipType,
        uiState.environment.showClouds
    ) {
        glView.updateEnvironment(
            nightFactor = uiState.environment.nightFactor,
            precipType = uiState.environment.precipType,
            showClouds = uiState.environment.showClouds
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize()
        )

        VillageHudOverlay(
            state = uiState,
            parallaxX = parallaxX,
            parallaxY = parallaxY,
            showPinFallbackDialog = showPinFallbackDialog,
            onDismissPinDialog = { showPinFallbackDialog = false },
            onCycleMode = viewModel::cycleSkyMode,
            onToggleUnit = viewModel::toggleTemperatureUnit,
            onRefreshWeather = {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    viewModel.refreshWeather(hasLocationPermission = true)
                } else {
                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            },
            onPinWidget = {
                val manager = AppWidgetManager.getInstance(context)
                val provider = ComponentName(context, VillageAppWidgetProvider::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
                    val callbackIntent = Intent(context, VillageAppWidgetProvider::class.java).apply {
                        action = VillageAppWidgetProvider.ACTION_REFRESH_WIDGET
                    }
                    val successCallback = PendingIntent.getBroadcast(
                        context,
                        0,
                        callbackIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val requested = manager.requestPinAppWidget(provider, null, successCallback)
                    if (requested) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.pin_requested_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        showPinFallbackDialog = true
                    }
                } else {
                    showPinFallbackDialog = true
                }
            }
        )
    }
}
