package com.evgenijkafanov.temperaturemonitor.ui.screen

import android.content.Context
import android.media.ToneGenerator
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.evgenijkafanov.temperaturemonitor.ui.theme.ColorPalette
import com.evgenijkafanov.temperaturemonitor.viewmodel.MainViewModel

@Composable
fun MainScreen(viewModel: MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel()) {
    val state by viewModel.state.collectAsState()
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    
    val toneGenerator = remember {
        ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME)
    }
    
    val vibrator = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    LaunchedEffect(state.temperature, state.maxTemp, state.minTemp, state.soundEnabled) {
        state.temperature?.let { temp ->
            val isOverMax = temp > state.maxTemp
            val isUnderMin = temp < state.minTemp
            
            if ((isOverMax || isUnderMin) && state.soundEnabled) {
                // Воспроизводим звук
                toneGenerator.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 200)
                
                // Вибрация
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val vibratorToUse = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        (vibrator as? android.os.VibratorManager)?.defaultVibrator
                    } else {
                        vibrator as? Vibrator
                    }
                    vibratorToUse?.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    (vibrator as? Vibrator)?.vibrate(300)
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ColorPalette.Dark
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
                .verticalScroll(scrollState)
        ) {
            Text(
                text = "🌡️ Температурный Монитор",
                style = MaterialTheme.typography.titleLarge,
                color = ColorPalette.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            if (state.isSimulation) {
                Text(
                    text = "РЕЖИМ СИМУЛЯЦИИ",
                    style = MaterialTheme.typography.bodySmall,
                    color = ColorPalette.Cyan,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = ColorPalette.Card),
                modifier = Modifier.fillMaxWidth(),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Текущая температура", color = ColorPalette.TextSecondary)
                    Text(
                        text = state.temperature?.let { "${it.format(2)}°C" } ?: "--",
                        style = MaterialTheme.typography.displaySmall?.copy(fontWeight = FontWeight.Bold)
                            ?: MaterialTheme.typography.headlineLarge,
                        color = when {
                            state.temperature != null && state.temperature!! > state.maxTemp -> ColorPalette.Red
                            state.temperature != null && state.temperature!! < state.minTemp -> ColorPalette.BlueLight
                            else -> ColorPalette.Cyan
                        }
                    )
                    if (state.temperature != null && state.temperature!! > state.maxTemp) {
                        Text("🔥 ВЫСОКАЯ!", color = ColorPalette.Red, fontWeight = FontWeight.Bold)
                    }
                    if (state.temperature != null && state.temperature!! < state.minTemp) {
                        Text("❄️ НИЗКАЯ!", color = ColorPalette.BlueLight, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = ColorPalette.Card),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    ThresholdRow(
                        label = "Макс: ${state.maxTemp}°C",
                        onMinus = { viewModel.decrementMax() },
                        onPlus = { viewModel.incrementMax() }
                    )
                    ThresholdRow(
                        label = "Мин: ${state.minTemp}°C",
                        onMinus = { viewModel.decrementMin() },
                        onPlus = { viewModel.incrementMin() }
                    )
                    Button(
                        onClick = { viewModel.toggleSound() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = if (state.soundEnabled) ColorPalette.Cyan else ColorPalette.Accent)
                    ) {
                        Text(if (state.soundEnabled) "🔊 Звук ВКЛ" else "🔇 Звук ВЫКЛ", color = ColorPalette.White)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = ColorPalette.Card),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("История (последние 20):", color = ColorPalette.White, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    state.history.forEach { item ->
                        Text(
                            text = "${item.time}: ${item.temp.format(2)}°C" + when {
                                item.temp > state.maxTemp -> " 🔥"
                                item.temp < state.minTemp -> " ❄️"
                                else -> ""
                            },
                            color = when {
                                item.temp > state.maxTemp -> ColorPalette.Red
                                item.temp < state.minTemp -> ColorPalette.BlueLight
                                else -> ColorPalette.TextSecondary
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (!state.isConnected) {
                Button(
                    onClick = { viewModel.scanAndConnect() },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isScanning && !state.isSimulation,
                    colors = ButtonDefaults.buttonColors(containerColor = ColorPalette.Cyan)
                ) {
                    Text(if (state.isScanning) "Поиск..." else "📱 Подключиться к HC-05", color = ColorPalette.White)
                }
            } else {
                Button(
                    onClick = { viewModel.disconnect() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE74C3C))
                ) {
                    Text(if(state.isSimulation) "❌ Остановить симуляцию" else "❌ Отключиться", color = ColorPalette.White)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (state.isConnected) {
                    if (state.isSimulation) "✅ Симуляция активна" else "✅ Подключено"
                } else "⚪ Не подключено",
                color = ColorPalette.TextSecondary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )

            state.error?.let {
                Spacer(Modifier.height(8.dp))
                Text(text = it, color = ColorPalette.Red, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Примечание: Сначала спарьте HC-05 в настройках Bluetooth\n(PIN: 1234)",
                color = ColorPalette.TextMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ThresholdRow(label: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = ColorPalette.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleButton("-", onMinus)
            CircleButton("+", onPlus)
        }
    }
}

@Composable
private fun CircleButton(label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .size(60.dp)
            .clip(CircleShape)
            .background(ColorPalette.Accent),
        color = Color.Transparent
    ) {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
            colors = ButtonDefaults.buttonColors(containerColor = ColorPalette.Accent)
        ) {
            Text(label, color = ColorPalette.White)
        }
    }
}

private fun Double.format(digits: Int) = "%.${digits}f".format(this)

