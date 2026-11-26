package com.hongbong.smartcam

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hongbong.smartcam.settings.AppSettings
import com.hongbong.smartcam.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        setContent {
            SmartCamTheme { App(this) }
        }
    }
}

@Composable
private fun App(activity: ComponentActivity) {
    val context = LocalContext.current
    val vm: CamViewModel = viewModel()
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let { snackbar.showSnackbar(it); vm.message = null }
    }

    // 화면에 따라 상태바 아이콘 색을 바꾼다 (카메라 = 어두운 배경, 나머지 = 밝은 배경)
    val darkScreen = granted && !vm.showWelcome && !vm.showSettings && vm.photo == null
    LaunchedEffect(darkScreen) {
        if (darkScreen) activity.enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        else activity.enableEdgeToEdge(
            SystemBarStyle.light(0, 0x33000000), SystemBarStyle.light(0, 0x33000000)
        )
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(snackbar, Modifier.navigationBarsPadding().padding(bottom = 140.dp)) {
                Snackbar(it, containerColor = Ink, contentColor = androidx.compose.ui.graphics.Color.White)
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0)
    ) { _ ->
        when {
            vm.showWelcome -> WelcomeScreen(onStart = { vm.finishWelcome() })
            vm.showSettings -> SettingsScreen(vm)
            !granted -> PermissionScreen { launcher.launch(Manifest.permission.CAMERA) }
            vm.photo != null -> EditScreen(vm)
            else -> CameraScreen(vm)
        }
    }

    // 웰컴/설정이 끝난 뒤 카메라 권한 요청
    LaunchedEffect(vm.showWelcome, vm.showSettings) {
        if (!vm.showWelcome && !vm.showSettings && !granted) launcher.launch(Manifest.permission.CAMERA)
    }
}
