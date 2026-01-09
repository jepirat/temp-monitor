package com.evgenijkafanov.temperaturemonitor

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.evgenijkafanov.temperaturemonitor.service.TemperatureService
import com.evgenijkafanov.temperaturemonitor.ui.screen.MainScreen
import com.evgenijkafanov.temperaturemonitor.ui.theme.TemperatureMonitorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TemperatureMonitorTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppWithPermissions()
                }
            }
        }
    }

    @Composable
    private fun AppWithPermissions() {
        val permissions = listOf(
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            val allGranted = granted.values.all { it }
            if (allGranted) {
                startForegroundService(Intent(this, TemperatureService::class.java))
            }
        }
        val requested = remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            if (!requested.value) {
                permissionLauncher.launch(permissions.toTypedArray())
                requested.value = true
            }
        }

        MainScreen()
    }
}

