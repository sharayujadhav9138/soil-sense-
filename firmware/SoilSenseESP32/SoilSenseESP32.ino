/*
 * SoilSense ESP32 Firmware (BLE GATT + Wi-Fi AP/STA + mDNS + OTA + Pump Relay)
 *
 * Compatible with SoilSense Android App (com.aistudio.soilsense.krmvqp)
 * Pinout:
 *   - GPIO 34 (ADC1_CH6): Capacitive Soil Moisture Sensor
 *   - GPIO  4 (1-Wire):   DS18B20 Soil Temperature Sensor (4.7k pull-up to 3.3V)
 *   - GPIO 35 (ADC1_CH7): Analog Soil pH Probe Module
 *   - GPIO 16 / 17:       RS485 Modbus NPK Sensor (UART2 RX=16, TX=17)
 *   - GPIO 26:            Irrigation Pump / Solenoid Valve Relay
 */

#include <WiFi.h>
#include <WebServer.h>
#include <ESPmDNS.h>
#include <ArduinoOTA.h>
#include <Preferences.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>
#include <OneWire.h>
#include <DallasTemperature.h>
#include <ArduinoJson.h>

#define PIN_MOISTURE_ADC 34
#define PIN_DS18B20      4
#define PIN_PH_ADC       35
#define PIN_NPK_RX       16
#define PIN_NPK_TX       17
#define PIN_PUMP_RELAY   26
#define RELAY_ACTIVE_HIGH true

#define SERVICE_UUID        "4fafc201-1fb5-459e-8fcc-c5c9c331914b"
#define CHAR_TELEMETRY_UUID "beb5483e-36e1-4688-b7f5-ea07361b26a8"
#define CHAR_PUMP_UUID      "beb5483e-36e1-4688-b7f5-ea07361b26a9"
#define CHAR_WIFI_PROV_UUID "beb5483e-36e1-4688-b7f5-ea07361b26aa"
#define CHAR_CAL_UUID       "beb5483e-36e1-4688-b7f5-ea07361b26ab"

Preferences prefs;
WebServer server(80);
OneWire oneWire(PIN_DS18B20);
DallasTemperature ds18b20(&oneWire);

BLECharacteristic* pTelemetryChar = nullptr;
BLECharacteristic* pPumpChar = nullptr;
bool bleClientConnected = false;

String wifiSsid = "";
String wifiPass = "";
float dryAdc = 3200.0f;
float wetAdc = 1350.0f;
float phOffset = 0.0f;

bool pumpOn = false;
bool autoPump = false;
float moistureMin = 35.0f;
float moistureMax = 65.0f;

unsigned long lastSampleMs = 0;

struct SoilSample {
  int moistureRaw;
  float humidity;
  float tempC;
  float ph;
  float nPpm;
  float pPpm;
  float kPpm;
  float battery;
};

SoilSample latestSample = {2275, 50.0f, 24.0f, 6.5f, 180.0f, 22.0f, 160.0f, 96.0f};

void applyRelay(bool on) {
  pumpOn = on;
  digitalWrite(PIN_PUMP_RELAY, (on == RELAY_ACTIVE_HIGH) ? HIGH : LOW);
}

SoilSample readSensors() {
  SoilSample s;
  long adcSum = 0;
  for (int i = 0; i < 8; i++) {
    adcSum += analogRead(PIN_MOISTURE_ADC);
    delay(4);
  }
  s.moistureRaw = (int)(adcSum / 8);
  float span = dryAdc - wetAdc;
  float pct = (fabs(span) > 1.0f) ? ((dryAdc - s.moistureRaw) / span) * 100.0f : 50.0f;
  s.humidity = constrain(pct, 0.0f, 100.0f);

  ds18b20.requestTemperatures();
  float t = ds18b20.getTempCByIndex(0);
  s.tempC = (t == DEVICE_DISCONNECTED_C || t < -40.0f || t > 85.0f) ? 24.0f : t;

  long phSum = 0;
  for (int i = 0; i < 8; i++) {
    phSum += analogRead(PIN_PH_ADC);
    delay(4);
  }
  float phVolts = (phSum / 8.0f) * (3.3f / 4095.0f);
  s.ph = constrain(7.0f + ((2.5f - phVolts) / 0.18f) + phOffset, 0.0f, 14.0f);

  // Replace with RS485 Modbus query if NPK probe is attached on Serial2
  s.nPpm = latestSample.nPpm;
  s.pPpm = latestSample.pPpm;
  s.kPpm = latestSample.kPpm;
  s.battery = 96.0f;
  return s;
}

String buildTelemetryJson(const SoilSample& s) {
  StaticJsonDocument<320> doc;
  doc["humidity"] = roundf(s.humidity * 10.0f) / 10.0f;
  doc["moistureRaw"] = s.moistureRaw;
  doc["temp"] = roundf(s.tempC * 10.0f) / 10.0f;
  doc["ph"] = roundf(s.ph * 100.0f) / 100.0f;
  doc["n"] = s.nPpm;
  doc["p"] = s.pPpm;
  doc["k"] = s.kPpm;
  doc["battery"] = s.battery;
  doc["pumpOn"] = pumpOn;
  doc["autoPump"] = autoPump;
  doc["fw"] = "1.1.0";
  String out;
  serializeJson(doc, out);
  return out;
}

void evaluateAutoIrrigation(float humidity) {
  if (!autoPump) return;
  if (!pumpOn && humidity < moistureMin) {
    applyRelay(true);
  } else if (pumpOn && humidity >= moistureMax) {
    applyRelay(false);
  }
}

void connectWifi() {
  if (wifiSsid.length() > 0) {
    WiFi.mode(WIFI_STA);
    WiFi.begin(wifiSsid.c_str(), wifiPass.c_str());
    unsigned long start = millis();
    while (WiFi.status() != WL_CONNECTED && millis() - start < 12000) {
      delay(250);
    }
  }
  if (WiFi.status() != WL_CONNECTED) {
    WiFi.mode(WIFI_AP);
    WiFi.softAP("SoilSense-Setup");
  }
  if (MDNS.begin("soilsense")) {
    MDNS.addService("http", "tcp", 80);
  }
}

class ServerCallbacks : public BLEServerCallbacks {
  void onConnect(BLEServer*) override { bleClientConnected = true; }
  void onDisconnect(BLEServer* pServer) override {
    bleClientConnected = false;
    pServer->startAdvertising();
  }
};

class PumpCharCallbacks : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic* pChar) override {
    StaticJsonDocument<192> doc;
    if (deserializeJson(doc, pChar->getValue()) == DeserializationError::Ok) {
      if (doc.containsKey("auto")) autoPump = doc["auto"].as<bool>();
      if (doc.containsKey("min")) moistureMin = doc["min"].as<float>();
      if (doc.containsKey("max")) moistureMax = doc["max"].as<float>();
      if (doc.containsKey("pump")) applyRelay(doc["pump"].as<bool>());
      prefs.putBool("autoPump", autoPump);
      prefs.putFloat("mMin", moistureMin);
      prefs.putFloat("mMax", moistureMax);
    }
  }
};

class WifiProvCallbacks : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic* pChar) override {
    StaticJsonDocument<256> doc;
    if (deserializeJson(doc, pChar->getValue()) == DeserializationError::Ok) {
      wifiSsid = doc["ssid"] | "";
      wifiPass = doc["pass"] | "";
      prefs.putString("ssid", wifiSsid);
      prefs.putString("pass", wifiPass);
      connectWifi();
    }
  }
};

class CalCallbacks : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic* pChar) override {
    StaticJsonDocument<192> doc;
    if (deserializeJson(doc, pChar->getValue()) == DeserializationError::Ok) {
      if (doc.containsKey("dryAdc")) dryAdc = doc["dryAdc"].as<float>();
      if (doc.containsKey("wetAdc")) wetAdc = doc["wetAdc"].as<float>();
      if (doc.containsKey("phOffset")) phOffset = doc["phOffset"].as<float>();
      prefs.putFloat("dryAdc", dryAdc);
      prefs.putFloat("wetAdc", wetAdc);
      prefs.putFloat("phOffset", phOffset);
    }
  }
};

void setupHttpEndpoints() {
  server.on("/api/sensors", HTTP_GET, []() {
    latestSample = readSensors();
    evaluateAutoIrrigation(latestSample.humidity);
    server.send(200, "application/json", buildTelemetryJson(latestSample));
  });

  server.on("/api/pump", HTTP_POST, []() {
    StaticJsonDocument<192> doc;
    if (deserializeJson(doc, server.arg("plain")) == DeserializationError::Ok) {
      if (doc.containsKey("auto")) autoPump = doc["auto"].as<bool>();
      if (doc.containsKey("min")) moistureMin = doc["min"].as<float>();
      if (doc.containsKey("max")) moistureMax = doc["max"].as<float>();
      if (doc.containsKey("pump")) applyRelay(doc["pump"].as<bool>());
      prefs.putBool("autoPump", autoPump);
      prefs.putFloat("mMin", moistureMin);
      prefs.putFloat("mMax", moistureMax);
    }
    server.send(200, "application/json", buildTelemetryJson(latestSample));
  });

  server.begin();
}

void setup() {
  Serial.begin(115200);
  Serial2.begin(9600, SERIAL_8N1, PIN_NPK_RX, PIN_NPK_TX);
  pinMode(PIN_PUMP_RELAY, OUTPUT);
  applyRelay(false);
  ds18b20.begin();

  prefs.begin("soilsense", false);
  wifiSsid = prefs.getString("ssid", "");
  wifiPass = prefs.getString("pass", "");
  dryAdc = prefs.getFloat("dryAdc", 3200.0f);
  wetAdc = prefs.getFloat("wetAdc", 1350.0f);
  phOffset = prefs.getFloat("phOffset", 0.0f);
  autoPump = prefs.getBool("autoPump", false);
  moistureMin = prefs.getFloat("mMin", 35.0f);
  moistureMax = prefs.getFloat("mMax", 65.0f);

  connectWifi();
  setupHttpEndpoints();
  ArduinoOTA.setHostname("soilsense");
  ArduinoOTA.begin();

  BLEDevice::init("ESP32-SoilSense");
  BLEDevice::setMTU(256);
  BLEServer* pServer = BLEDevice::createServer();
  pServer->setCallbacks(new ServerCallbacks());
  BLEService* pService = pServer->createService(SERVICE_UUID);

  pTelemetryChar = pService->createCharacteristic(
    CHAR_TELEMETRY_UUID,
    BLECharacteristic::PROPERTY_READ | BLECharacteristic::PROPERTY_NOTIFY
  );
  pTelemetryChar->addDescriptor(new BLE2902());

  pPumpChar = pService->createCharacteristic(
    CHAR_PUMP_UUID,
    BLECharacteristic::PROPERTY_READ | BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_NOTIFY
  );
  pPumpChar->addDescriptor(new BLE2902());
  pPumpChar->setCallbacks(new PumpCharCallbacks());

  BLECharacteristic* pWifiChar = pService->createCharacteristic(
    CHAR_WIFI_PROV_UUID,
    BLECharacteristic::PROPERTY_WRITE
  );
  pWifiChar->setCallbacks(new WifiProvCallbacks());

  BLECharacteristic* pCalChar = pService->createCharacteristic(
    CHAR_CAL_UUID,
    BLECharacteristic::PROPERTY_WRITE
  );
  pCalChar->setCallbacks(new CalCallbacks());

  pService->start();
  pServer->getAdvertising()->addServiceUUID(SERVICE_UUID);
  pServer->getAdvertising()->start();
}

void loop() {
  server.handleClient();
  ArduinoOTA.handle();

  if (millis() - lastSampleMs >= 5000) {
    lastSampleMs = millis();
    latestSample = readSensors();
    evaluateAutoIrrigation(latestSample.humidity);
    String json = buildTelemetryJson(latestSample);
    pTelemetryChar->setValue(json.c_str());
    if (bleClientConnected) {
      pTelemetryChar->notify();
    }
  }
}
