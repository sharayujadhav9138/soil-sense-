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
import android.util.Log
import com.example.data.model.Esp32TelemetryParser
import com.example.data.model.ParsedTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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

    private var activeGatt: BluetoothGatt? = null
    private var scanCallback: ScanCallback? = null
    private var onTelemetryReceived: ((String, ParsedTelemetry) -> Unit)? = null

    fun setTelemetryListener(listener: (address: String, telemetry: ParsedTelemetry) -> Unit) {
        onTelemetryReceived = listener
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
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    _state.update {
                        it.copy(
                            status = BleLinkStatus.CONNECTED,
                            connectedAddress = address,
                            connectedName = displayName ?: gatt.device.name ?: address,
                            statusMessage = "Connected to ESP32. Discovering soil telemetry services..."
                        )
                    }
                    try {
                        gatt.discoverServices()
                    } catch (e: SecurityException) {
                        Log.w(TAG, "Missing permission discovering GATT services", e)
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    try {
                        gatt.close()
                    } catch (_: Exception) {
                    }
                    if (activeGatt == gatt) activeGatt = null
                    _state.update {
                        it.copy(
                            status = BleLinkStatus.IDLE,
                            connectedAddress = null,
                            connectedName = null,
                            statusMessage = "Disconnected from ESP32 node."
                        )
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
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
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                        } else {
                            @Suppress("DEPRECATION")
                            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            gatt.writeDescriptor(cccd)
                        }
                    }
                    gatt.readCharacteristic(soilChar)
                    _state.update {
                        it.copy(statusMessage = "Subscribed to live ESP32 soil telemetry notifications.")
                    }
                } catch (e: SecurityException) {
                    Log.w(TAG, "Missing BLE permission subscribing to telemetry", e)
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
        val rawText = bytes.toString(Charsets.UTF_8).trim()
        if (rawText.isEmpty()) return
        val parsed = Esp32TelemetryParser.parse(rawText)
        _state.update {
            it.copy(
                lastRawPacket = rawText,
                lastTelemetry = parsed ?: it.lastTelemetry,
                statusMessage = if (parsed != null) {
                    "Live telemetry received: ${String.format("%.1f", parsed.moisturePercent)}% moisture, pH ${String.format("%.1f", parsed.ph)}"
                } else {
                    "Received raw BLE packet (unrecognized format): $rawText"
                }
            )
        }
        if (parsed != null) {
            onTelemetryReceived?.invoke(address, parsed)
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        try {
            activeGatt?.disconnect()
            activeGatt?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing GATT: ${e.message}")
        } finally {
            activeGatt = null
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
        val SOILSENSE_SERVICE_UUID: UUID = UUID.fromString("4fafc201-1fb5-459e-8fcc-c5c9c331914b")
        val SOILSENSE_TELEMETRY_CHAR_UUID: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a8")
        val NORDIC_UART_SERVICE_UUID: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        val NORDIC_UART_TX_CHAR_UUID: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
