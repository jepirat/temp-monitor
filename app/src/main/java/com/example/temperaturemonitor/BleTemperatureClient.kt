package com.example.temperaturemonitor

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

class BleTemperatureClient(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter = bluetoothManager.adapter
    private val scanner = adapter?.bluetoothLeScanner

    private var gatt: BluetoothGatt? = null

    private val _state = MutableStateFlow<BleState>(BleState.Idle)
    val state: StateFlow<BleState> = _state

    // TODO: подставьте реальные UUID сервиса и характеристики CH-05
    private val serviceUuid = UUID.fromString("00001809-0000-1000-8000-00805f9b34fb")
    private val characteristicUuid = UUID.fromString("00002a1c-0000-1000-8000-00805f9b34fb")
    private val cccdUuid = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (scanner == null) return
        _state.value = BleState.Scanning
        val filters = listOf(
            ScanFilter.Builder().setDeviceName("CH-05").build()
        )
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(filters, settings, scanCallback)
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanner?.stopScan(scanCallback)
        if (_state.value is BleState.Scanning) _state.value = BleState.Idle
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        gatt?.close()
        gatt = null
        _state.value = BleState.Idle
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            val device = result?.device ?: return
            stopScan()
            _state.value = BleState.Connecting(device.name ?: "CH-05")
            gatt = device.connectGatt(context, false, gattCallback)
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                _state.value = BleState.Discovering
                gatt.discoverServices()
            } else {
                _state.value = BleState.Error("Disconnected: $status")
                gatt.close()
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _state.value = BleState.Error("Service discovery failed: $status")
                return
            }
            val characteristic = gatt.getService(serviceUuid)?.getCharacteristic(characteristicUuid)
            if (characteristic == null) {
                _state.value = BleState.Error("Characteristic not found")
                return
            }
            gatt.setCharacteristicNotification(characteristic, true)
            val cccd = characteristic.getDescriptor(cccdUuid)
            if (cccd != null) {
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                gatt.writeDescriptor(cccd)
            } else {
                gatt.readCharacteristic(characteristic)
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (descriptor.characteristic.uuid == characteristicUuid && status == BluetoothGatt.GATT_SUCCESS) {
                gatt.readCharacteristic(descriptor.characteristic)
            }
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _state.value = BleState.Error("Read failed: $status")
                return
            }
            val temp = parseDouble(characteristic.value)
            scope.launch(Dispatchers.Main) { _state.value = BleState.Connected(temp) }
            // При необходимости подписки раскомментируйте
            // gatt.setCharacteristicNotification(characteristic, true)
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            val temp = parseDouble(characteristic.value)
            scope.launch(Dispatchers.Main) { _state.value = BleState.Connected(temp) }
        }
    }

    private fun parseDouble(bytes: ByteArray): Double {
        return when (bytes.size) {
            8 -> ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).double
            4 -> ByteBuffer.wrap(byteArrayOf(*bytes, 0, 0, 0, 0)).order(ByteOrder.LITTLE_ENDIAN).double
            else -> Double.NaN
        }
    }
}

sealed interface BleState {
    object Idle : BleState
    object Scanning : BleState
    data class Connecting(val name: String) : BleState
    object Discovering : BleState
    data class Connected(val value: Double) : BleState
    data class Error(val message: String) : BleState
}
