package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.ConnectionType
import com.example.data.model.Esp32Device
import com.example.data.model.SoilPlot
import com.example.hardware.BleHardwareState
import com.example.hardware.BleLinkStatus
import com.example.hardware.DiscoveredBleNode
import com.example.hardware.Esp32BleManager
import com.example.hardware.Esp32WifiClient
import com.example.localization.LocalAppStrings
import com.example.ui.components.SoilSenseTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSoilTelemetryColors
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun DevicesScreen(
    devices: List<Esp32Device>,
    plots: List<SoilPlot>,
    bleState: BleHardwareState,
    isBusy: Boolean,
    onStartBleScan: () -> Unit,
    onStopBleScan: () -> Unit,
    onConnectBle: (address: String, name: String) -> Unit,
    onDisconnectBle: () -> Unit,
    onRegisterDevice: (
        name: String,
        connectionType: ConnectionType,
        address: String,
        assignedPlotId: String?,
        dryCal: Double,
        wetCal: Double
    ) -> Unit,
    onUpdateDevice: (
        device: Esp32Device,
        name: String,
        address: String,
        assignedPlotId: String?,
        dryCal: Double,
        wetCal: Double
    ) -> Unit,
    onDeleteDevice: (String) -> Unit,
    onSyncWifiDevice: (Esp32Device) -> Unit,
    onProvisionWifiOverBle: (ssid: String, password: String) -> Unit = { _, _ -> },
    onStartBleBackgroundService: (String) -> Unit = {},
    onShowMessage: (String) -> Unit,
    onOpenFirmwareGuide: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val telemetry = LocalSoilTelemetryColors.current
    val strings = LocalAppStrings.current

    var showAddWifiDialog by remember { mutableStateOf(false) }
    var showProvisionWifiDialog by remember { mutableStateOf(false) }
    var editingDevice by remember { mutableStateOf<Esp32Device?>(null) }
    var pendingBleConnect by remember { mutableStateOf<Pair<String, String>?>(null) }

    val requiredBlePermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasBlePermissions(): Boolean = requiredBlePermissions.all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allGranted = grants.values.all { it }
        if (allGranted) {
            val connectTarget = pendingBleConnect
            pendingBleConnect = null
            if (connectTarget != null) {
                onConnectBle(connectTarget.first, connectTarget.second)
            } else {
                onStartBleScan()
            }
        } else {
            pendingBleConnect = null
            onShowMessage("Bluetooth permission is needed to scan and connect to ESP32 sensor nodes.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        SoilSenseTopBar(
            title = strings.esp32Title,
            esp32Connected = bleState.status == BleLinkStatus.CONNECTED,
            pairedDevicesCount = devices.size,
            onBack = onBack
        )
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            // ESP32 Hero Hardware Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_esp32_sensor_node_1795716227560),
                                contentDescription = "ESP32 SoilSense wireless sensor module",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(MaterialTheme.shapes.medium)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = strings.esp32Title,
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Text(
                                    text = strings.esp32Subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (bleState.status == BleLinkStatus.SCANNING) {
                                        onStopBleScan()
                                    } else if (hasBlePermissions()) {
                                        onStartBleScan()
                                    } else {
                                        pendingBleConnect = null
                                        blePermissionLauncher.launch(requiredBlePermissions)
                                    }
                                },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("devices_scan_ble_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.BluetoothSearching,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (bleState.status == BleLinkStatus.SCANNING) {
                                        strings.stopScan
                                    } else {
                                        strings.scanBleNodes
                                    }
                                )
                            }

                            FilledTonalButton(
                                onClick = { showAddWifiDialog = true },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("devices_add_wifi_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Wifi,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.pairWifiEsp32)
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenFirmwareGuide,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("devices_firmware_guide_button")
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.esp32GuideButton)
                        }
                    }
                }
            }

            // Live BLE Connection / Status Card
            if (bleState.status != BleLinkStatus.IDLE || bleState.statusMessage != null) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = if (bleState.status == BleLinkStatus.CONNECTED) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (bleState.status == BleLinkStatus.SCANNING || bleState.status == BleLinkStatus.CONNECTING) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            imageVector = if (bleState.status == BleLinkStatus.CONNECTED) {
                                                Icons.Rounded.BluetoothConnected
                                            } else {
                                                Icons.Rounded.Bluetooth
                                            },
                                            contentDescription = null,
                                            tint = if (bleState.status == BleLinkStatus.CONNECTED) telemetry.optimal else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = when (bleState.status) {
                                            BleLinkStatus.SCANNING -> "Scanning Nearby BLE..."
                                            BleLinkStatus.CONNECTING -> "Connecting to ESP32..."
                                            BleLinkStatus.CONNECTED -> "Connected: ${bleState.connectedName ?: bleState.connectedAddress}"
                                            BleLinkStatus.ERROR -> "Bluetooth Status"
                                            BleLinkStatus.IDLE -> "BLE Link Ready"
                                        },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }

                                if (bleState.status == BleLinkStatus.CONNECTED || bleState.status == BleLinkStatus.CONNECTING) {
                                    TextButton(
                                        onClick = onDisconnectBle,
                                        modifier = Modifier.testTag("ble_disconnect_button")
                                    ) {
                                        Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Disconnect")
                                    }
                                }
                            }

                            bleState.statusMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            bleState.lastTelemetry?.let { t ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Last BLE Packet -> Moisture: ${String.format(Locale.US, "%.1f", t.moisturePercent)}% | Temp: ${String.format(Locale.US, "%.1f", t.temperatureC)}°C | pH: ${String.format(Locale.US, "%.2f", t.ph)}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            if (bleState.status == BleLinkStatus.CONNECTED) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = { showProvisionWifiDialog = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(strings.provisionWifiTitle)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onStartBleBackgroundService(bleState.connectedName ?: "ESP32")
                                            onShowMessage("Background BLE monitoring notification started.")
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Keep Alive")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Discovered Nearby BLE Devices
            if (bleState.discoveredNodes.isNotEmpty()) {
                item {
                    Text(
                        text = "Discovered BLE Devices (${bleState.discoveredNodes.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(bleState.discoveredNodes, key = { it.address }) { node ->
                    val alreadySaved = devices.any { it.address.equals(node.address, ignoreCase = true) }
                    DiscoveredBleCard(
                        node = node,
                        alreadySaved = alreadySaved,
                        onPairAndConnect = {
                            if (!alreadySaved) {
                                onRegisterDevice(
                                    node.name.take(80),
                                    ConnectionType.BLE,
                                    node.address,
                                    plots.firstOrNull()?.id,
                                    3200.0,
                                    1350.0
                                )
                            }
                            if (hasBlePermissions()) {
                                onConnectBle(node.address, node.name)
                            } else {
                                pendingBleConnect = node.address to node.name
                                blePermissionLauncher.launch(requiredBlePermissions)
                            }
                        }
                    )
                }
            }

            // Registered ESP32 Devices (Persisted in Firestore)
            item {
                Text(
                    text = "Registered ESP32 Nodes (${devices.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (devices.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(38.dp)
                            )
                            Text("No ESP32 nodes paired yet", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Scan via Bluetooth LE when your ESP32 is powered on, or register its local Wi-Fi IP endpoint (e.g., http://192.168.4.1/api/sensors) to sync telemetry.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(devices, key = { it.id }) { device ->
                    val assignedPlot = plots.firstOrNull { it.id == device.assignedPlotId }
                    val isBleConnected = bleState.status == BleLinkStatus.CONNECTED &&
                        bleState.connectedAddress.equals(device.address, ignoreCase = true)

                    RegisteredEsp32Card(
                        device = device,
                        assignedPlotName = assignedPlot?.name,
                        isBleConnected = isBleConnected,
                        isBusy = isBusy,
                        onConnectOrSync = {
                            if (device.resolvedConnectionType() == ConnectionType.WIFI) {
                                onSyncWifiDevice(device)
                            } else if (isBleConnected) {
                                onDisconnectBle()
                            } else if (hasBlePermissions()) {
                                onConnectBle(device.address, device.name)
                            } else {
                                pendingBleConnect = device.address to device.name
                                blePermissionLauncher.launch(requiredBlePermissions)
                            }
                        },
                        onConfigure = { editingDevice = device },
                        onDelete = { onDeleteDevice(device.id) }
                    )
                }
            }
        }
        }
    }

    if (showAddWifiDialog) {
        AddWifiEsp32Dialog(
            plots = plots,
            onDismiss = { showAddWifiDialog = false },
            onAdd = { name, url, plotId, dryCal, wetCal ->
                showAddWifiDialog = false
                onRegisterDevice(name, ConnectionType.WIFI, url, plotId, dryCal, wetCal)
            }
        )
    }

    if (showProvisionWifiDialog) {
        ProvisionWifiOverBleDialog(
            onDismiss = { showProvisionWifiDialog = false },
            onSend = { ssid, pass ->
                showProvisionWifiDialog = false
                onProvisionWifiOverBle(ssid, pass)
            }
        )
    }

    editingDevice?.let { target ->
        EditEsp32Dialog(
            device = target,
            plots = plots,
            onDismiss = { editingDevice = null },
            onSave = { name, address, plotId, dryCal, wetCal ->
                editingDevice = null
                onUpdateDevice(target, name, address, plotId, dryCal, wetCal)
            }
        )
    }
}

@Composable
private fun DiscoveredBleCard(
    node: DiscoveredBleNode,
    alreadySaved: Boolean,
    onPairAndConnect: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(node.name, style = MaterialTheme.typography.titleSmall)
                    if (node.looksLikeEsp32) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "ESP32",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${node.address} • ${node.rssi} dBm",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onPairAndConnect,
                modifier = Modifier.testTag("ble_connect_${node.address}")
            ) {
                Text(if (alreadySaved) "Connect" else "Pair")
            }
        }
    }
}

@Composable
private fun RegisteredEsp32Card(
    device: Esp32Device,
    assignedPlotName: String?,
    isBleConnected: Boolean,
    isBusy: Boolean,
    onConnectOrSync: () -> Unit,
    onConfigure: () -> Unit,
    onDelete: () -> Unit
) {
    val isWifi = device.resolvedConnectionType() == ConnectionType.WIFI
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isWifi) Icons.Rounded.Wifi else Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(device.name, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = device.address,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Plot: ${assignedPlotName ?: "Unassigned"} • Cal Dry ${device.dryCalibrationRaw.toInt()} / Wet ${device.wetCalibrationRaw.toInt()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row {
                    IconButton(
                        onClick = onConfigure,
                        modifier = Modifier.testTag("device_edit_${device.id}")
                    ) {
                        Icon(Icons.Rounded.SettingsInputComponent, contentDescription = "Configure ESP32")
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("device_delete_${device.id}")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove ESP32",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "${device.resolvedConnectionType().label} • Batt ${device.batteryPercent.toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Button(
                    onClick = onConnectOrSync,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("device_action_${device.id}")
                ) {
                    Icon(
                        imageVector = if (isWifi) Icons.Rounded.Sync else Icons.Rounded.BluetoothConnected,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        when {
                            isWifi -> "Fetch Live"
                            isBleConnected -> "Disconnect"
                            else -> "Connect BLE"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AddWifiEsp32Dialog(
    plots: List<SoilPlot>,
    onDismiss: () -> Unit,
    onAdd: (name: String, endpointUrl: String, plotId: String?, dryCal: Double, wetCal: Double) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("ESP32 Soil Node 1") }
    var endpoint by rememberSaveable { mutableStateOf("http://soilsense.local/api/sensors") }
    var isDiscovering by remember { mutableStateOf(false) }
    var selectedPlotId by rememberSaveable { mutableStateOf(plots.firstOrNull()?.id) }
    var dryCal by rememberSaveable { mutableStateOf("3200") }
    var wetCal by rememberSaveable { mutableStateOf("1350") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pair Wi-Fi ESP32 Node") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("Node Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("wifi_device_name_input")
                )
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it; errorText = null },
                    label = { Text("ESP32 HTTP Endpoint *") },
                    placeholder = { Text("http://soilsense.local/api/sensors") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("wifi_device_url_input")
                )
                TextButton(
                    onClick = {
                        isDiscovering = true
                        scope.launch {
                            val discovered = Esp32WifiClient().discoverMdnsEndpoint(context)
                            isDiscovering = false
                            if (discovered != null) {
                                endpoint = discovered
                                errorText = null
                            } else {
                                errorText = "No soilsense.local mDNS node found on Wi-Fi. Enter IP manually (e.g. 192.168.4.1/api/sensors)."
                            }
                        }
                    },
                    enabled = !isDiscovering
                ) {
                    Text(if (isDiscovering) "Searching LAN (mDNS)..." else "Auto-Discover soilsense.local on Wi-Fi")
                }
                if (plots.isNotEmpty()) {
                    Text("Assign to Soil Plot", style = MaterialTheme.typography.labelMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        plots.forEach { plot ->
                            FilterChip(
                                selected = selectedPlotId == plot.id,
                                onClick = { selectedPlotId = plot.id },
                                label = { Text(plot.name) }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dryCal,
                        onValueChange = { dryCal = it },
                        label = { Text("ADC Dry") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wetCal,
                        onValueChange = { wetCal = it },
                        label = { Text("ADC Wet") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dry = dryCal.toDoubleOrNull()
                    val wet = wetCal.toDoubleOrNull()
                    val cleanUrl = endpoint.trim()
                    when {
                        name.isBlank() -> errorText = "Enter a name for this ESP32 node."
                        cleanUrl.isBlank() || cleanUrl.contains(" ") -> errorText = "Enter a valid ESP32 local IP or HTTP endpoint."
                        dry == null || dry !in 0.0..4095.0 -> errorText = "ADC Dry must be between 0 and 4095."
                        wet == null || wet !in 0.0..4095.0 -> errorText = "ADC Wet must be between 0 and 4095."
                        kotlin.math.abs(dry - wet) < 1.0 -> errorText = "ADC Dry and ADC Wet values must differ."
                        else -> onAdd(
                            name.trim(),
                            cleanUrl,
                            selectedPlotId,
                            dry,
                            wet
                        )
                    }
                },
                modifier = Modifier.testTag("wifi_device_save_button")
            ) {
                Text("Save ESP32")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EditEsp32Dialog(
    device: Esp32Device,
    plots: List<SoilPlot>,
    onDismiss: () -> Unit,
    onSave: (name: String, address: String, plotId: String?, dryCal: Double, wetCal: Double) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(device.name) }
    var address by rememberSaveable { mutableStateOf(device.address) }
    var selectedPlotId by rememberSaveable { mutableStateOf(device.assignedPlotId) }
    var dryCal by rememberSaveable { mutableStateOf(device.dryCalibrationRaw.toInt().toString()) }
    var wetCal by rememberSaveable { mutableStateOf(device.wetCalibrationRaw.toInt().toString()) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure ESP32 Node") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("Node Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it; errorText = null },
                    label = { Text(if (device.resolvedConnectionType() == ConnectionType.WIFI) "HTTP Endpoint" else "BLE MAC Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (plots.isNotEmpty()) {
                    Text("Assigned Soil Plot", style = MaterialTheme.typography.labelMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        plots.forEach { plot ->
                            FilterChip(
                                selected = selectedPlotId == plot.id,
                                onClick = { selectedPlotId = plot.id },
                                label = { Text(plot.name) }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dryCal,
                        onValueChange = { dryCal = it; errorText = null },
                        label = { Text("ADC Dry (0-4095)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wetCal,
                        onValueChange = { wetCal = it; errorText = null },
                        label = { Text("ADC Wet (0-4095)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dry = dryCal.toDoubleOrNull()
                    val wet = wetCal.toDoubleOrNull()
                    when {
                        name.isBlank() -> errorText = "Node name cannot be blank."
                        address.isBlank() -> errorText = "Address or endpoint cannot be blank."
                        dry == null || dry !in 0.0..4095.0 -> errorText = "ADC Dry must be between 0 and 4095."
                        wet == null || wet !in 0.0..4095.0 -> errorText = "ADC Wet must be between 0 and 4095."
                        kotlin.math.abs(dry - wet) < 1.0 -> errorText = "ADC Dry and ADC Wet values must differ."
                        else -> onSave(
                            name.trim(),
                            address.trim(),
                            selectedPlotId,
                            dry,
                            wet
                        )
                    }
                }
            ) { Text("Update") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun Esp32FirmwareGuideDialog(
    onDismiss: () -> Unit,
    onCopySnippet: (String) -> Unit
) {
    val sampleJson = """{"humidity":48.5,"temp":24.2,"ph":6.6,"n":45,"p":22,"k":38,"battery":94,"fw":"1.0"}"""
    val arduinoSnippet = """
// SoilSense ESP32 Telemetry Contract (BLE + Wi-Fi HTTP)
// BLE Service UUID:  ${Esp32BleManager.SOILSENSE_SERVICE_UUID}
// Telemetry Char:    ${Esp32BleManager.SOILSENSE_TELEMETRY_CHAR_UUID}
// Also supports Nordic UART Service (6e400001-...)
//
// Suggested ESP32 Pinout:
// - Soil Humidity / Moisture -> GPIO 34 (ADC1_CH6)
// - DS18B20 Soil Temp (1-Wire) -> GPIO 4 (4.7k pull-up)
// - Analog Soil pH Sensor -> GPIO 35 (ADC1_CH7)
// - RS485 NPK Sensor -> UART2 RX=GPIO16, TX=GPIO17
//
// JSON Response (GET /api/sensors or BLE Notify):
// $sampleJson
""".trimIndent()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ESP32 Firmware & Sensor Guide") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Flash your ESP32 to serve JSON over either Bluetooth LE or local Wi-Fi HTTP. SoilSense automatically parses incoming packets and logs them to your assigned plot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("BLE GATT UUIDs", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Service:\n${Esp32BleManager.SOILSENSE_SERVICE_UUID}\n\nCharacteristic (Read/Notify):\n${Esp32BleManager.SOILSENSE_TELEMETRY_CHAR_UUID}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("JSON Payload Format", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = sampleJson,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Recommended ESP32 Pinout", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "• Soil Humidity Sensor: GPIO 34\n• Soil Temp (DS18B20): GPIO 4\n• Soil pH Probe Module: GPIO 35\n• NPK RS485 Sensor: GPIO 16 (RX) / 17 (TX)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCopySnippet(arduinoSnippet) },
                modifier = Modifier.testTag("firmware_copy_button")
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy Spec")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ProvisionWifiOverBleDialog(
    onDismiss: () -> Unit,
    onSend: (ssid: String, password: String) -> Unit
) {
    var ssid by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Provision Wi-Fi over BLE") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Send your farm or home Wi-Fi credentials directly to the connected ESP32 node.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = ssid,
                    onValueChange = { ssid = it; errorText = null },
                    label = { Text("Wi-Fi SSID *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Wi-Fi Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (ssid.isBlank()) {
                        errorText = "Enter Wi-Fi SSID."
                    } else {
                        onSend(ssid.trim(), password)
                    }
                }
            ) { Text("Send to ESP32") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
