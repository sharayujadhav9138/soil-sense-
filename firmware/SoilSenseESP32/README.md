# SoilSense ESP32 Firmware

Ready-to-flash Arduino/PlatformIO sketch for SoilSense ESP32 sensor nodes.

## Libraries Required (Arduino Library Manager)
- `OneWire`
- `DallasTemperature`
- `ArduinoJson` (v6/v7)

## Features
- **BLE GATT Service** (`4fafc201-1fb5-459e-8fcc-c5c9c331914b`) with 256-byte MTU telemetry notifications, pump relay control, Wi-Fi provisioning over BLE, and calibration NVS persistence.
- **Wi-Fi SoftAP + STA**: Starts `SoilSense-Setup` (`http://192.168.4.1/api/sensors`) when unprovisioned, or connects to your farm Wi-Fi and advertises `http://soilsense.local/api/sensors` via mDNS.
- **OTA Updates**: Flash updates wirelessly via `ArduinoOTA` (`soilsense.local`).
- **Auto-Irrigation Relay (`GPIO 26`)**: Turns the pump/solenoid ON below `moistureMin` and OFF at `moistureMax` when `autoPump` is enabled.
