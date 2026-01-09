package com.example.temperaturemonitor

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.MainScope

class MainActivity : ComponentActivity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = BleTemperatureClient(this, scope)

        val permissions = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }.toTypedArray()
        val permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { granted ->
            if (granted.values.all { it }) client.startScan()
        }

        setContent {
            val state by client.state.collectAsState()
            var upperLimit by rememberSaveable { mutableStateOf("38.0") }
            var lowerLimit by rememberSaveable { mutableStateOf("35.0") }

            Surface {
                TemperatureScreen(
                    state = state,
                    upperLimit = upperLimit,
                    lowerLimit = lowerLimit,
                    onUpperChange = { upperLimit = it },
                    onLowerChange = { lowerLimit = it },
                    onScan = { permissionLauncher.launch(permissions) },
                    onStop = { client.stopScan(); client.disconnect() }
                )
            }
        }
    }
}

@Composable
private fun TemperatureScreen(
    state: BleState,
    upperLimit: String,
    lowerLimit: String,
    onUpperChange: (String) -> Unit,
    onLowerChange: (String) -> Unit,
    onScan: () -> Unit,
    onStop: () -> Unit
) {
    val upper = upperLimit.toDoubleOrNull()
    val lower = lowerLimit.toDoubleOrNull()
    val alert = state is BleState.Connected && (
        (upper != null && state.value > upper) || (lower != null && state.value < lower)
    )
    val context = LocalContext.current
    val vibrator = remember { context.getSystemService(Vibrator::class.java) }
    val tone = remember { ToneGenerator(AudioManager.STREAM_ALARM, 100) }

    LaunchedEffect(alert) {
        if (alert) {
            tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 800)
            vibrator?.vibrate(
                VibrationEffect.createOneShot(600, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("CH-05 Monitor", style = MaterialTheme.typography.headlineMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = upperLimit,
                onValueChange = onUpperChange,
                label = { Text("Верхний порог") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = lowerLimit,
                onValueChange = onLowerChange,
                label = { Text("Нижний порог") },
                modifier = Modifier.weight(1f)
            )
        }

        when (state) {
            is BleState.Idle -> Text("Ожидание")
            is BleState.Scanning -> Text("Сканирование...")
            is BleState.Connecting -> Text("Подключение к ${state.name}")
            is BleState.Discovering -> Text("Поиск сервисов...")
            is BleState.Connected -> Text("Температура: ${state.value}")
            is BleState.Error -> Text("Ошибка: ${state.message}", color = MaterialTheme.colorScheme.error)
        }

        if (alert) {
            Text("СИГНАЛ: выход за пределы!", color = MaterialTheme.colorScheme.error)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onScan, enabled = state !is BleState.Scanning) { Text("Сканировать") }
            OutlinedButton(onClick = onStop) { Text("Стоп") }
        }
    }
}
