package com.example.hardware

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.data.model.Esp32TelemetryParser
import com.example.data.model.ParsedTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class DiscoveredBleNode(
    val name: String,
    val address: String,
    val rssi: Int,
    val looksLikeEsp32: Boolean
)

enum class BleLinkStatus {
    IDLE,
    SCANNING,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class BleHardwareState(
    val status: BleLinkStatus = BleLinkStatus.IDLE,
    val bluetoothAvailable: Boolean = true,
    val bluetoothEnabled: Boolean = false,
    val discoveredNodes: List<DiscoveredBleNode> = emptyList(),
    val connectedAddress: String? = null,
    val connectedName: String? = null,
    val lastRawPacket: String? = null,
    val lastTelemetry: ParsedTelemetry? = null,
    val statusMessage: String? = null
)

class Esp32BleManager(context: Context) {
    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _state = MutableStateFlow(
        BleHardwareState(
            bluetoothAvailable = bluetoothAdapter != null,
            bluetoothEnabled = bluetoothAdapter?.isEnabled == true
        )
    )
    val state: StateFlow<BleHardwareState> = _state.asStateFlow()

    @Volatile
    private var activeGatt: BluetoothGatt? = null
    private var scanCallback: ScanCallback? = null
    private var onTelemetryReceived: ((String, ParsedTelemetry) -> Unit)? = null
    @Volatile
    private var deviceCalibrations: Map<String, Pair<Double, Double>> = emptyMap()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scanTimeoutRunnable = Runnable { stopScan() }
    private val packetBufferLock = Any()
    private val packetBuffer = StringBuilder()

    fun setTelemetryListener(listener: (address: String, telemetry: ParsedTelemetry) -> Unit) {
        onTelemetryReceived = listener
    }

    fun updateDeviceCalibrations(calibrationsByAddress: Map<String, Pair<Double, Double>>) {
        deviceCalibrations = calibrationsByAddress.mapKeys { it.key.uppercase(Locale.US) }
    }

    fun refreshAdapterStatus() {
        _state.update {
            it.copy(
                bluetoothAvailable = bluetoothAdapter != null,
                bluetoothEnabled = bluetoothAdapter?.isEnabled == true
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _state.update {
                it.copy(
                    status = BleLinkStatus.ERROR,
                    bluetoothAvailable = false,
                    statusMessage = "This device does not support Bluetooth Low Energy."
                )
            }
            return
        }
        if (!adapter.isEnabled) {
            _state.update {
                it.copy(
                    status = BleLinkStatus.ERROR,
                    bluetoothEnabled = false,
                    statusMessage = "Turn on Bluetooth in system settings to scan for ESP32 sensor nodes."
                )
            }
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _state.update {
                it.copy(
                    status = BleLinkStatus.ERROR,
                    statusMessage = "BLE scanner is unavailable right now."
                )
            }
            return
        }

        stopScan()
        _state.update {
            it.copy(
                status = BleLinkStatus.SCANNING,
                bluetoothEnabled = true,
                discoveredNodes = emptyList(),
                statusMessage = "Scanning for nearby ESP32 & BLE soil sensors..."
            )
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val address = device.address ?: return
                val rawName = result.scanRecord?.deviceName ?: device.name ?: "Unnamed BLE Device"
                val upper = rawName.uppercase()
                val looksLikeEsp = upper.contains("ESP32") ||
                    upper.contains("SOIL") ||
                    upper.contains("SENSE") ||
                    upper.contains("AGRI") ||
                    result.scanRecord?.serviceUuids?.any {
                        it.uuid == SOILSENSE_SERVICE_UUID || it.uuid == NORDIC_UART_SERVICE_UUID
                    } == true

                val node = DiscoveredBleNode(
                    name = rawName,
                    address = address,
                    rssi = result.rssi,
                    looksLikeEsp32 = looksLikeEsp
                )
                _state.update { current ->
                    val updated = current.discoveredNodes
                        .filterNot { it.address == address }
                        .plus(node)
                        .sortedWith(compareByDescending<DiscoveredBleNode> { it.looksLikeEsp32 }.thenByDescending { it.rssi })
                    current.copy(discoveredNodes = updated)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                Log.w(TAG, "BLE scan failed with code $errorCode")
                _state.update {
                    it.copy(
                        status = BleLinkStatus.ERROR,
                        statusMessage = "BLE scan failed (code $errorCode). Ensure Bluetooth is enabled."
                    )
                }
            }
        }
        scanCallback = callback

        try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, callback)
            mainHandler.removeCallbacks(scanTimeoutRunnable)
            mainHandler.postDelayed(scanTimeoutRunnable, SCAN_TIMEOUT_MS)
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing BLE scan permission", e)
            _state.update {
                it.copy(
                    status = BleLinkStatus.ERROR,
                    statusMessage = "Bluetooth permission is required to scan for ESP32 devices."
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        mainHandler.removeCallbacks(scanTimeoutRunnable)
        val cb = scanCallback ?: return
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(cb)
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping BLE scan: ${e.message}")
        } finally {
            scanCallback = null
            _state.update { current ->
                if (current.status == BleLinkStatus.SCANNING) {
                    current.copy(
                        status = if (current.connectedAddress != null) BleLinkStatus.CONNECTED else BleLinkStatus.IDLE,
                        statusMessage = if (current.discoveredNodes.isEmpty()) {
                            "Scan finished. No nearby ESP32 devices detected."
                        } else {
                            "Found ${current.discoveredNodes.size} nearby Bluetooth device(s)."
                        }
                    )
                } else {
                    current
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String, displayName: String? = null) {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _state.update {
                it.copy(
                    status = BleLinkStatus.ERROR,
                    statusMessage = "Enable Bluetooth before connecting to an ESP32 sensor."
                )
            }
            return
        }
        stopScan()
        disconnect()

        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            _state.update {
                it.copy(
                    status = BleLinkStatus.ERROR,
                    statusMessage = "Invalid BLE MAC address: $address"
                )
            }
            return
        }

        _state.update {
            it.copy(
                status = BleLinkStatus.CONNECTING,
                connectedAddress = address,
                connectedName = displayName ?: address,
                statusMessage = "Connecting to ${displayName ?: address}..."
            )
        }

        val gattCallback = object : BluetoothGattCallback() {
            private var pendingReadCharacteristic: BluetoothGattCharacteristic? = null

            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (activeGatt != null && activeGatt !== gatt) {
                    if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        runCatching { gatt.close() }
                    }
                    return
                }
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    synchronized(packetBufferLock) { packetBuffer.clear() }
                    _state.update {
                        it.copy(
                            status = BleLinkStatus.CONNECTED,
                            connectedAddress = address,
                            connectedName = displayName ?: gatt.device.name ?: address,
                            statusMessage = "Connected to ESP32. Negotiating MTU & discovering soil services..."
                        )
                    }
                    try {
                        val mtuRequested = gatt.requestMtu(256)
                        if (!mtuRequested) {
                            gatt.discoverServices()
                        }
                    } catch (e: SecurityException) {
                        Log.w(TAG, "Missing permission discovering GATT services", e)
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    runCatching { gatt.close() }
                    if (activeGatt === gatt) activeGatt = null
                    pendingReadCharacteristic = null
                    synchronized(packetBufferLock) { packetBuffer.clear() }
                    val msg = if (status == BluetoothGatt.GATT_SUCCESS) {
                        "Disconnected from ESP32 node."
                    } else {
                        "ESP32 disconnected (GATT status $status)."
                    }
                    _state.update {
                        it.copy(
                            status = BleLinkStatus.IDLE,
                            connectedAddress = null,
                            connectedName = null,
                            statusMessage = msg
                        )
                    }
                }
            }

            override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                if (activeGatt !== gatt) return
                try {
                    gatt.discoverServices()
                } catch (e: SecurityException) {
                    Log.w(TAG, "Missing permission discovering GATT services after MTU change", e)
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (activeGatt !== gatt) return
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    _state.update {
                        it.copy(statusMessage = "GATT service discovery failed (status $status).")
                    }
                    return
                }
                val soilChar = gatt.getService(SOILSENSE_SERVICE_UUID)
                    ?.getCharacteristic(SOILSENSE_TELEMETRY_CHAR_UUID)
                    ?: gatt.getService(NORDIC_UART_SERVICE_UUID)
                        ?.getCharacteristic(NORDIC_UART_TX_CHAR_UUID)

                if (soilChar == null) {
                    _state.update {
                        it.copy(
                            statusMessage = "Connected, but SoilSense or Nordic UART telemetry service was not found. Check ESP32 firmware UUIDs."
                        )
                    }
                    return
                }

                try {
                    gatt.setCharacteristicNotification(soilChar, true)
                    val cccd = soilChar.getDescriptor(CCCD_UUID)
                    if (cccd != null) {
                        pendingReadCharacteristic = soilChar
                        val writeStarted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothGatt.GATT_SUCCESS
                        } else {
                            @Suppress("DEPRECATION")
                            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            gatt.writeDescriptor(cccd)
                        }
                        if (!writeStarted) {
                            pendingReadCharacteristic = null
                            gatt.readCharacteristic(soilChar)
                        }
                    } else {
                        gatt.readCharacteristic(soilChar)
                    }
                    _state.update {
                        it.copy(statusMessage = "Subscribed to live ESP32 soil telemetry notifications.")
                    }
                } catch (e: SecurityException) {
                    Log.w(TAG, "Missing BLE permission subscribing to telemetry", e)
                }
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int
            ) {
                if (activeGatt !== gatt) return
                val charToRead = pendingReadCharacteristic ?: return
                pendingReadCharacteristic = null
                try {
                    gatt.readCharacteristic(charToRead)
                } catch (e: SecurityException) {
                    Log.w(TAG, "Missing BLE permission reading characteristic", e)
                }
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                handleIncomingBytes(address, value)
            }

            @Deprecated("Deprecated in Android 13")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                @Suppress("DEPRECATION")
                val value = characteristic.value ?: return
                handleIncomingBytes(address, value)
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    handleIncomingBytes(address, value)
                }
            }

            @Deprecated("Deprecated in Android 13")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    @Suppress("DEPRECATION")
                    val value = characteristic.value ?: return
                    handleIncomingBytes(address, value)
                }
            }
        }

        try {
            activeGatt = device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing BLUETOOTH_CONNECT permission", e)
            _state.update {
                it.copy(
                    status = BleLinkStatus.ERROR,
                    connectedAddress = null,
                    statusMessage = "Bluetooth Connect permission is required to link your ESP32."
                )
            }
        }
    }

    private fun handleIncomingBytes(address: String, bytes: ByteArray) {
        val rawChunk = bytes.toString(Charsets.UTF_8)
        val trimmed = rawChunk.trim()
        if (trimmed.isEmpty()) return

        val cal = deviceCalibrations[address.uppercase(Locale.US)]
        val directParsed = Esp32TelemetryParser.parse(trimmed, cal?.first, cal?.second)
        if (directParsed != null) {
            synchronized(packetBufferLock) { packetBuffer.clear() }
            emitParsedTelemetry(address, trimmed, directParsed)
            return
        }

        // Reassemble chunked BLE / Nordic UART notifications (e.g. 20-byte MTU splits)
        val completedPayloads = mutableListOf<String>()
        synchronized(packetBufferLock) {
            packetBuffer.append(rawChunk)
            if (packetBuffer.length > MAX_PACKET_BUFFER_CHARS) {
                packetBuffer.clear()
                return
            }
            var bufferStr = packetBuffer.toString()
            if (bufferStr.contains('\n')) {
                val lines = bufferStr.split('\n')
                for (i in 0 until lines.size - 1) {
                    val line = lines[i].trim()
                    if (line.isNotEmpty()) completedPayloads.add(line)
                }
                packetBuffer.clear()
                packetBuffer.append(lines.last())
                bufferStr = packetBuffer.toString()
            }
            val startIdx = bufferStr.indexOf('{')
            val endIdx = bufferStr.lastIndexOf('}')
            if (startIdx >= 0 && endIdx > startIdx) {
                val candidate = bufferStr.substring(startIdx, endIdx + 1)
                if (Esp32TelemetryParser.parse(candidate, cal?.first, cal?.second) != null) {
                    completedPayloads.add(candidate)
                    packetBuffer.delete(0, endIdx + 1)
                }
            }
        }

        if (completedPayloads.isNotEmpty()) {
            completedPayloads.forEach { payload ->
                val parsed = Esp32TelemetryParser.parse(payload, cal?.first, cal?.second)
                if (parsed != null) {
                    emitParsedTelemetry(address, payload, parsed)
                }
            }
        } else {
            _state.update {
                it.copy(
                    lastRawPacket = trimmed,
                    statusMessage = "Receiving BLE telemetry packet..."
                )
            }
        }
    }

    private fun emitParsedTelemetry(address: String, rawText: String, parsed: ParsedTelemetry) {
        _state.update {
            it.copy(
                lastRawPacket = rawText,
                lastTelemetry = parsed,
                statusMessage = "Live telemetry received: ${String.format(Locale.US, "%.1f", parsed.moisturePercent)}% moisture, pH ${String.format(Locale.US, "%.1f", parsed.ph)}"
            )
        }
        onTelemetryReceived?.invoke(address, parsed)
    }

    fun sendWifiCredentials(ssid: String, password: String): Boolean {
        val payload = JSONObject().apply {
            put("ssid", ssid.trim())
            put("pass", password)
        }.toString()
        val ok = writeCharacteristicPayload(SOILSENSE_WIFI_PROV_CHAR_UUID, payload)
        _state.update {
            it.copy(
                statusMessage = if (ok) "Wi-Fi credentials sent to ESP32 over BLE."
                else "Connect to an ESP32 over BLE with Wi-Fi provisioning support first."
            )
        }
        return ok
    }

    fun sendPumpCommand(
        pumpOn: Boolean,
        autoMode: Boolean,
        minMoisture: Double,
        maxMoisture: Double
    ): Boolean {
        val payload = JSONObject().apply {
            put("pump", pumpOn)
            put("auto", autoMode)
            put("min", minMoisture)
            put("max", maxMoisture)
        }.toString()
        val ok = writeCharacteristicPayload(SOILSENSE_PUMP_CHAR_UUID, payload)
        _state.update {
            it.copy(
                statusMessage = if (ok) {
                    if (pumpOn) "Pump relay ON sent via BLE." else "Pump relay OFF sent via BLE."
                } else {
                    "Connect via BLE to send pump command."
                }
            )
        }
        return ok
    }

    fun sendCalibration(dryAdc: Double, wetAdc: Double, phOffset: Double): Boolean {
        val payload = JSONObject().apply {
            put("dryAdc", dryAdc)
            put("wetAdc", wetAdc)
            put("phOffset", phOffset)
        }.toString()
        return writeCharacteristicPayload(SOILSENSE_CAL_CHAR_UUID, payload)
    }

    @SuppressLint("MissingPermission")
    private fun writeCharacteristicPayload(charUuid: UUID, jsonPayload: String): Boolean {
        val gatt = activeGatt ?: return false
        val char = gatt.getService(SOILSENSE_SERVICE_UUID)?.getCharacteristic(charUuid) ?: return false
        val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(
                    char,
                    bytes,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                ) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                char.value = bytes
                @Suppress("DEPRECATION")
                char.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(char)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing BLE permission writing characteristic $charUuid", e)
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        val gatt = activeGatt
        activeGatt = null
        synchronized(packetBufferLock) { packetBuffer.clear() }
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing GATT: ${e.message}")
        } finally {
            _state.update {
                it.copy(
                    status = BleLinkStatus.IDLE,
                    connectedAddress = null,
                    connectedName = null
                )
            }
        }
    }

    companion object {
        private const val TAG = "Esp32BleManager"
        private const val SCAN_TIMEOUT_MS = 15_000L
        private const val MAX_PACKET_BUFFER_CHARS = 1024
        val SOILSENSE_SERVICE_UUID: UUID = UUID.fromString("4fafc201-1fb5-459e-8fcc-c5c9c331914b")
        val SOILSENSE_TELEMETRY_CHAR_UUID: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a8")
        val SOILSENSE_PUMP_CHAR_UUID: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a9")
        val SOILSENSE_WIFI_PROV_CHAR_UUID: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26aa")
        val SOILSENSE_CAL_CHAR_UUID: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26ab")
        val NORDIC_UART_SERVICE_UUID: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        val NORDIC_UART_TX_CHAR_UUID: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
