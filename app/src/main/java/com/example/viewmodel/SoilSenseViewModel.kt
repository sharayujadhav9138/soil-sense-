package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SoilSenseRepository
import com.example.data.model.ConnectionType
import com.example.data.model.Esp32Device
import com.example.data.model.FarmScale
import com.example.data.model.ParsedTelemetry
import com.example.data.model.ReadingSource
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.SoilType
import com.example.data.model.TempUnit
import com.example.data.model.UserProfile
import com.example.hardware.BleHardwareState
import com.example.hardware.Esp32BleManager
import com.example.hardware.Esp32WifiClient
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class SoilSenseViewModel(
    private val repository: SoilSenseRepository,
    private val bleManager: Esp32BleManager,
    private val wifiClient: Esp32WifiClient,
    val currentUserId: String,
    val initialEmail: String,
    val initialDisplayName: String
) : ViewModel() {

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error, "profile") }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val plotsState: StateFlow<UiState<List<SoilPlot>>> = repository.observePlots(currentUserId)
        .map<List<SoilPlot>, UiState<List<SoilPlot>>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error, "plots") }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val devicesState: StateFlow<UiState<List<Esp32Device>>> = repository.observeDevices(currentUserId)
        .map<List<Esp32Device>, UiState<List<Esp32Device>>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error, "devices") }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val readingsState: StateFlow<UiState<List<SensorReading>>> = repository.observeReadings(currentUserId)
        .map<List<SensorReading>, UiState<List<SensorReading>>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error, "readings") }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val bleState: StateFlow<BleHardwareState> = bleManager.state

    private val _selectedPlotId = MutableStateFlow<String?>(null)
    val selectedPlotId: StateFlow<String?> = _selectedPlotId.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    init {
        bleManager.setTelemetryListener { address, telemetry ->
            handleLiveBleTelemetry(address, telemetry)
        }
    }

    fun selectPlot(plotId: String?) {
        _selectedPlotId.value = plotId
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun postFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun saveAccountProfile(
        fullName: String,
        farmName: String,
        location: String,
        soilType: SoilType,
        farmScale: FarmScale,
        tempUnit: TempUnit,
        createStarterPlot: Boolean = false,
        starterPlotName: String = "",
        starterCrop: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createUserProfile(
                userId = currentUserId,
                fullName = fullName,
                email = initialEmail,
                farmName = farmName,
                location = location,
                soilType = soilType,
                farmScale = farmScale,
                tempUnit = tempUnit
            )
            if (result.isSuccess && createStarterPlot && starterPlotName.isNotBlank() && starterCrop.isNotBlank()) {
                val plotResult = repository.createPlot(
                    userId = currentUserId,
                    name = starterPlotName,
                    cropType = starterCrop,
                    soilType = soilType,
                    areaSqm = 25.0,
                    moistureMin = 35.0,
                    moistureMax = 65.0,
                    phMin = 6.0,
                    phMax = 7.2
                )
                plotResult.getOrNull()?.let { _selectedPlotId.value = it }
            }
            _isBusy.value = false
            _feedbackMessage.value = if (result.isSuccess) {
                "Account profile saved."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to save profile."
            }
        }
    }

    fun createPlot(
        name: String,
        cropType: String,
        soilType: SoilType,
        areaSqm: Double,
        moistureMin: Double,
        moistureMax: Double,
        phMin: Double,
        phMax: Double,
        notes: String?
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createPlot(
                userId = currentUserId,
                name = name,
                cropType = cropType,
                soilType = soilType,
                areaSqm = areaSqm,
                moistureMin = moistureMin,
                moistureMax = moistureMax,
                phMin = phMin,
                phMax = phMax,
                notes = notes
            )
            _isBusy.value = false
            result.onSuccess { newId ->
                _selectedPlotId.value = newId
                _feedbackMessage.value = "Plot \"$name\" created."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to create plot."
            }
        }
    }

    fun updatePlot(
        plotId: String,
        name: String,
        cropType: String,
        soilType: SoilType,
        areaSqm: Double,
        moistureMin: Double,
        moistureMax: Double,
        phMin: Double,
        phMax: Double,
        linkedDeviceId: String?,
        notes: String?
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updatePlot(
                userId = currentUserId,
                plotId = plotId,
                name = name,
                cropType = cropType,
                soilType = soilType,
                areaSqm = areaSqm,
                moistureMin = moistureMin,
                moistureMax = moistureMax,
                phMin = phMin,
                phMax = phMax,
                linkedDeviceId = linkedDeviceId,
                notes = notes
            )
            _isBusy.value = false
            _feedbackMessage.value = if (result.isSuccess) {
                "Plot updated."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to update plot."
            }
        }
    }

    fun deletePlot(plotId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deletePlot(currentUserId, plotId)
            _isBusy.value = false
            if (_selectedPlotId.value == plotId) {
                _selectedPlotId.value = null
            }
            _feedbackMessage.value = if (result.isSuccess) {
                "Plot deleted."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to delete plot."
            }
        }
    }

    fun logManualReading(
        plotId: String,
        moisturePercent: Double,
        temperatureC: Double,
        ph: Double,
        nitrogenPpm: Double,
        phosphorusPpm: Double,
        potassiumPpm: Double,
        note: String?
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addReading(
                userId = currentUserId,
                plotId = plotId,
                source = ReadingSource.MANUAL,
                moisturePercent = moisturePercent,
                temperatureC = temperatureC,
                ph = ph,
                nitrogenPpm = nitrogenPpm,
                phosphorusPpm = phosphorusPpm,
                potassiumPpm = potassiumPpm,
                note = note
            )
            _isBusy.value = false
            _feedbackMessage.value = if (result.isSuccess) {
                "Soil reading logged to cloud."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not log reading."
            }
        }
    }

    fun deleteReading(readingId: String) {
        viewModelScope.launch {
            val result = repository.deleteReading(currentUserId, readingId)
            _feedbackMessage.value = if (result.isSuccess) {
                "Reading removed."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not delete reading."
            }
        }
    }

    // --- ESP32 Hardware (BLE & Wi-Fi) ---

    fun startBleScan() {
        bleManager.refreshAdapterStatus()
        bleManager.startScan()
    }

    fun stopBleScan() {
        bleManager.stopScan()
    }

    fun connectBleDevice(address: String, displayName: String) {
        bleManager.connect(address, displayName)
    }

    fun disconnectBleDevice() {
        bleManager.disconnect()
    }

    fun registerEsp32Device(
        name: String,
        connectionType: ConnectionType,
        address: String,
        assignedPlotId: String?,
        dryCalibrationRaw: Double = 3200.0,
        wetCalibrationRaw: Double = 1350.0
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val finalAddress = if (connectionType == ConnectionType.WIFI) {
                wifiClient.normalizeUrl(address) ?: address.trim()
            } else {
                address.trim()
            }
            val result = repository.addDevice(
                userId = currentUserId,
                name = name,
                connectionType = connectionType,
                address = finalAddress,
                assignedPlotId = assignedPlotId,
                dryCalibrationRaw = dryCalibrationRaw,
                wetCalibrationRaw = wetCalibrationRaw
            )
            _isBusy.value = false
            _feedbackMessage.value = if (result.isSuccess) {
                "ESP32 node \"$name\" registered."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to register ESP32 node."
            }
        }
    }

    fun updateEsp32Device(
        device: Esp32Device,
        name: String,
        address: String,
        assignedPlotId: String?,
        dryCalibrationRaw: Double,
        wetCalibrationRaw: Double
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateDevice(
                userId = currentUserId,
                deviceId = device.id,
                name = name,
                address = address,
                assignedPlotId = assignedPlotId,
                batteryPercent = device.batteryPercent,
                firmwareVersion = device.firmwareVersion,
                dryCalibrationRaw = dryCalibrationRaw,
                wetCalibrationRaw = wetCalibrationRaw
            )
            _isBusy.value = false
            _feedbackMessage.value = if (result.isSuccess) {
                "ESP32 settings updated."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to update ESP32 node."
            }
        }
    }

    fun deleteEsp32Device(deviceId: String) {
        viewModelScope.launch {
            val result = repository.deleteDevice(currentUserId, deviceId)
            _feedbackMessage.value = if (result.isSuccess) {
                "ESP32 node removed."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to remove ESP32 node."
            }
        }
    }

    fun syncWifiEsp32(device: Esp32Device, fallbackPlotId: String? = null) {
        viewModelScope.launch {
            val targetPlotId = device.assignedPlotId ?: fallbackPlotId ?: firstPlotId()
            if (targetPlotId == null) {
                _feedbackMessage.value = "Create a soil plot first so ESP32 readings have a zone to save into."
                return@launch
            }
            _isBusy.value = true
            val telemetryResult = wifiClient.fetchTelemetry(device.address)
            telemetryResult.onSuccess { telemetry ->
                saveTelemetryToCloud(
                    plotId = targetPlotId,
                    device = device,
                    source = ReadingSource.ESP32_WIFI,
                    telemetry = telemetry
                )
            }.onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Failed to reach ESP32 over Wi-Fi."
            }
            _isBusy.value = false
        }
    }

    private fun handleLiveBleTelemetry(address: String, telemetry: ParsedTelemetry) {
        viewModelScope.launch {
            val devices = (devicesState.value as? UiState.Success)?.data.orEmpty()
            val matchedDevice = devices.firstOrNull { it.address.equals(address, ignoreCase = true) }
            val targetPlotId = matchedDevice?.assignedPlotId ?: _selectedPlotId.value ?: firstPlotId()
            if (targetPlotId == null) {
                _feedbackMessage.value = "BLE packet received, but no soil plot exists yet to store it."
                return@launch
            }
            saveTelemetryToCloud(
                plotId = targetPlotId,
                device = matchedDevice,
                source = ReadingSource.ESP32_BLE,
                telemetry = telemetry
            )
        }
    }

    private suspend fun saveTelemetryToCloud(
        plotId: String,
        device: Esp32Device?,
        source: ReadingSource,
        telemetry: ParsedTelemetry
    ) {
        val addResult = repository.addReading(
            userId = currentUserId,
            plotId = plotId,
            source = source,
            moisturePercent = telemetry.moisturePercent,
            temperatureC = telemetry.temperatureC,
            ph = telemetry.ph,
            nitrogenPpm = telemetry.nitrogenPpm,
            phosphorusPpm = telemetry.phosphorusPpm,
            potassiumPpm = telemetry.potassiumPpm,
            deviceId = device?.id,
            batteryPercent = telemetry.batteryPercent,
            note = "Synced via ${source.label}"
        )
        if (device != null && (telemetry.batteryPercent != null || telemetry.firmwareVersion != null)) {
            repository.updateDevice(
                userId = currentUserId,
                deviceId = device.id,
                name = device.name,
                address = device.address,
                assignedPlotId = device.assignedPlotId,
                batteryPercent = telemetry.batteryPercent ?: device.batteryPercent,
                firmwareVersion = telemetry.firmwareVersion ?: device.firmwareVersion,
                dryCalibrationRaw = device.dryCalibrationRaw,
                wetCalibrationRaw = device.wetCalibrationRaw
            )
        }
        _feedbackMessage.value = if (addResult.isSuccess) {
            "Synced ${String.format("%.1f", telemetry.moisturePercent)}% moisture from ${source.label}."
        } else {
            addResult.exceptionOrNull()?.localizedMessage ?: "Failed to save ESP32 reading."
        }
    }

    private fun firstPlotId(): String? =
        (plotsState.value as? UiState.Success)?.data?.firstOrNull()?.id

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<UiState<T>>.emitStreamError(
        error: Throwable,
        streamName: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $streamName", rootError)
        emit(UiState.Error(rootError.message ?: "Failed to sync $streamName"))
    }

    fun cleanupHardware() {
        bleManager.stopScan()
        bleManager.disconnect()
    }

    override fun onCleared() {
        super.onCleared()
        cleanupHardware()
    }

    private companion object {
        const val TAG = "SoilSenseVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
