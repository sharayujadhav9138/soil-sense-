const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_grower_01";
const BOB_UID = "bob_grower_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function validProfilePayload(uid, ts = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    fullName: "Aarav Patel",
    email: "aarav@soilsense.example",
    farmName: "Sunridge Terrace Farm",
    location: "Pune, MH",
    soilType: "LOAM",
    farmScale: "SMALLHOLDER",
    tempUnit: "CELSIUS",
    profileCompleted: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPlotPayload(uid, ts = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    name: "Greenhouse Bed A",
    cropType: "Tomatoes",
    soilType: "LOAM",
    areaSqm: 45,
    moistureMin: 35,
    moistureMax: 65,
    phMin: 6.0,
    phMax: 7.2,
    notes: "Drip line zone 1",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validDevicePayload(uid, plotId, ts = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    name: "ESP32 Moisture Node 1",
    connectionType: "WIFI",
    address: "http://192.168.4.1/api/sensors",
    assignedPlotId: plotId,
    batteryPercent: 95,
    dryCalibrationRaw: 3200,
    wetCalibrationRaw: 1350,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validReadingPayload(uid, plotId, deviceId, ts = new Date(Date.now() - 3000)) {
  return {
    userId: uid,
    plotId,
    deviceId,
    source: "ESP32_WIFI",
    moisturePercent: 48.5,
    temperatureC: 24.2,
    ph: 6.6,
    nitrogenPpm: 42,
    phosphorusPpm: 18,
    potassiumPpm: 35,
    batteryPercent: 95,
    note: "Synced via ESP32 Wi-Fi",
    createdAt: ts,
    updatedAt: ts,
  };
}

// --- 1. UNAUTHENTICATED ACCESS DENIAL ---

test("Unauthenticated user cannot read or write any SoilSense collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("plots").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("readings").get());
});

// --- 2. USER PROFILE CREATE / UPDATE / PII ISOLATION ---

test("Owner can create and update SoilSense account profile; shadow/ghost fields & future timestamps rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update mirroring SoilSenseRepository.createUserProfile()
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "Aarav P.",
      farmName: "Sunridge Organic Plots",
      tempUnit: "FAHRENHEIT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field ("Shadow Update")
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      farmName: "Future Farm",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject listing /users collection (PII protection)
  await assertFails(aliceDb.collection("users").get());
});

// --- 3. CROSS-USER ISOLATION ---

test("Cross-user reads and writes are strictly denied across profiles, plots, devices, and readings", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).set(validProfilePayload(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("plots").doc("bob_plot").set(validPlotPayload(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("devices").doc("bob_esp").set(validDevicePayload(BOB_UID, "bob_plot"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("plots").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("plots").doc("bob_plot").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("devices").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("readings").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("plots").doc("bob_plot").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

// --- 4. PLOTS, ESP32 DEVICES & SENSOR READINGS (KOTLIN PARITY) ---

test("Owner CRUD works for plots, ESP32 devices, and readings; orphan readings & @DocumentId 'id' rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create plot
  const plotRef = aliceDb.collection("users").doc(ALICE_UID).collection("plots").doc("plot_alpha");
  await assertSucceeds(plotRef.set(validPlotPayload(ALICE_UID, created)));

  // List plots (matches SoilSenseRepository.observePlots)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("plots").get());

  // Update plot with nullable optional fields (matches SoilSenseRepository.updatePlot)
  await assertSucceeds(
    plotRef.update({
      name: "Greenhouse Bed A1",
      linkedDeviceId: null,
      notes: null,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject plot with @DocumentId "id" key in body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("plots").doc("plot_bad").set({
      id: "plot_bad",
      ...validPlotPayload(ALICE_UID, created),
    })
  );

  // Create & update ESP32 device
  const devRef = aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("esp32_01");
  await assertSucceeds(devRef.set(validDevicePayload(ALICE_UID, "plot_alpha", created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertSucceeds(
    devRef.update({
      batteryPercent: 88,
      firmwareVersion: "1.2.0",
      assignedPlotId: "plot_alpha",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Create reading referencing existing plot succeeds
  const readingRef = aliceDb.collection("users").doc(ALICE_UID).collection("readings").doc("read_01");
  await assertSucceeds(readingRef.set(validReadingPayload(ALICE_UID, "plot_alpha", "esp32_01")));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("readings").get());

  // Orphan reading referencing non-existent plot MUST fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("readings")
      .doc("read_orphan")
      .set(validReadingPayload(ALICE_UID, "missing_plot_id", "esp32_01"))
  );

  // Out-of-bounds humidity (> 100) MUST fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("readings")
      .doc("read_bad_moisture")
      .set({
        ...validReadingPayload(ALICE_UID, "plot_alpha", "esp32_01"),
        moisturePercent: 145,
      })
  );

  // Legacy EC field MUST be rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("readings")
      .doc("read_rejected_ec")
      .set({
        ...validReadingPayload(ALICE_UID, "plot_alpha", "esp32_01"),
        ecUsCm: 410,
      })
  );

  // Delete reading, device, plot
  await assertSucceeds(readingRef.delete());
  await assertSucceeds(devRef.delete());
  await assertSucceeds(plotRef.delete());
});
