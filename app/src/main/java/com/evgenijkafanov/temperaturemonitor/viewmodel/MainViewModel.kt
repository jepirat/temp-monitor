package com.evgenijkafanov.temperaturemonitor.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.evgenijkafanov.temperaturemonitor.bluetooth.BluetoothManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel : ViewModel() {
    private val bluetoothManager = BluetoothManager()

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var listenJob: Job? = null

    fun scanAndConnect() {
        viewModelScope.launch {
            _state.update { it.copy(isScanning = true, error = null) }
            val device = bluetoothManager.findHc05()
            if (device == null) {
                _state.update { it.copy(isScanning = false, error = "HC-05 не найден. Спарьте устройство в настройках.") }
                return@launch
            }
            val socket = bluetoothManager.connect(device)
            if (socket == null) {
                _state.update { it.copy(isScanning = false, error = "Не удалось подключиться") }
                return@launch
            }
            _state.update { it.copy(isScanning = false, isConnected = true, error = null) }
            listenJob?.cancel()
            listenJob = viewModelScope.launch {
                bluetoothManager.listen(socket).collect { temp ->
                    _state.update { st ->
                        val history = listOf(HistoryItem.now(temp)) + st.history.take(19)
                        st.copy(temperature = temp, history = history)
                    }
                }
            }
        }
    }

    fun disconnect() {
        listenJob?.cancel()
        _state.update { UiState() }
    }

    fun incrementMax() {
        _state.update { it.copy(maxTemp = it.maxTemp + 1) }
    }

    fun decrementMax() {
        _state.update { it.copy(maxTemp = maxOf(it.minTemp + 1, it.maxTemp - 1)) }
    }

    fun incrementMin() {
        _state.update { it.copy(minTemp = minOf(it.maxTemp - 1, it.minTemp + 1)) }
    }

    fun decrementMin() {
        _state.update { it.copy(minTemp = maxOf(0, it.minTemp - 1)) }
    }

    fun toggleSound() {
        _state.update { it.copy(soundEnabled = !it.soundEnabled) }
    }

    data class UiState(
        val isScanning: Boolean = false,
        val isConnected: Boolean = false,
        val temperature: Double? = null,
        val history: List<HistoryItem> = emptyList(),
        val maxTemp: Int = 30,
        val minTemp: Int = 20,
        val soundEnabled: Boolean = true,
        val error: String? = null,
    )

    data class HistoryItem(val time: String, val temp: Double) {
        companion object {
            fun now(temp: Double): HistoryItem {
                val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
                return HistoryItem(time, temp)
            }
        }
    }
}

