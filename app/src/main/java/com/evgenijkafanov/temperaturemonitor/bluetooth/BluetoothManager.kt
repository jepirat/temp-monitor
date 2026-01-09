package com.evgenijkafanov.temperaturemonitor.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID

class BluetoothManager {
    private val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()

    suspend fun findHc05(): BluetoothDevice? = withContext(Dispatchers.IO) {
        adapter?.bondedDevices?.firstOrNull { device -> device.name?.contains("HC-05") == true }
    }

    suspend fun connect(device: BluetoothDevice): BluetoothSocket? = withContext(Dispatchers.IO) {
        try {
            val uuid = device.uuids?.firstOrNull()?.uuid ?: SPP_UUID
            val socket = device.createRfcommSocketToServiceRecord(uuid)
            adapter?.cancelDiscovery()
            socket.connect()
            socket
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun listen(socket: BluetoothSocket): Flow<Double> = callbackFlow {
        val reader = BufferedReader(InputStreamReader(socket.inputStream))
        val job = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            try {
                var line: String?
                while (socket.isConnected) {
                    line = reader.readLine()
                    if (line != null) {
                        val temp = parseTemperature(line)
                        if (temp != null) trySend(temp)
                    } else {
                        break
                    }
                }
            } catch (e: Exception) {
                // stop silently
            } finally {
                socket.close()
                close()
            }
        }
        awaitClose {
            job.cancel()
            socket.close()
        }
    }

    private fun parseTemperature(input: String): Double? {
        val regex = Regex("is:\\s*([\\d.]+)\\s*C", RegexOption.IGNORE_CASE)
        val match = regex.find(input)
        return match?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}

