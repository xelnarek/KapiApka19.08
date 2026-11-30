const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_gate_1";
const BOB_UID = "bob_gate_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated and anonymous users cannot read or write GATE collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const anonDb = testEnv.authenticatedContext("anon_1", {
    firebase: { sign_in_provider: "anonymous" },
  }).firestore();
  const nowTs = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("gate_deliveries").get());
  await assertFails(anonDb.collection("gate_deliveries").get());
  await assertFails(
    unauthDb.collection("gate_deliveries").doc("del-1").set({
      reference: "AWZ-1",
      kind: "IMPORT",
      supplier: "Trans",
      plannedUnits: 5,
      alley: "AL-1",
      notes: "",
      createdAt: Date.now(),
      updatedAt: Date.now(),
      createdByUid: "anon_1",
      updatedByUid: "anon_1",
      serverCreatedAt: nowTs,
      serverUpdatedAt: nowTs,
    })
  );
  await assertFails(
    anonDb.collection("gate_units").doc("unit-1").set({
      deliveryId: "del-1",
      externalCode: "EB-101",
      unitType: "PALETA",
      state: "IN_STAGING",
      createdAt: Date.now(),
      updatedAt: Date.now(),
      createdByUid: "anon_1",
      updatedByUid: "anon_1",
      serverCreatedAt: nowTs,
      serverUpdatedAt: nowTs,
    })
  );
});

test("Authenticated GATE operator: valid delivery, unit block/unblock, photo metadata, and partial updates succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const createdTs = new Date(Date.now() - 5000);
  const nowMs = Date.now();

  await assertSucceeds(
    aliceDb.collection("gate_deliveries").doc("del-1").set({
      reference: "AWZ-2026-01",
      kind: "IMPORT",
      supplier: "Kontrahent Alfa",
      plannedUnits: 12,
      grossWeightKg: 420.5,
      alley: "AL-01",
      notes: "Rampa poranna",
      createdAt: nowMs,
      updatedAt: nowMs,
      plannedAt: nowMs + 3600000,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: createdTs,
      serverUpdatedAt: createdTs,
    })
  );

  // Another authenticated operator can confirm arrival & update ramp without altering creator fields
  await assertSucceeds(
    bobDb.collection("gate_deliveries").doc("del-1").update({
      ramp: "R-03",
      arrivedAt: nowMs + 1000,
      updatedAt: nowMs + 1000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampering immutable createdByUid fails
  await assertFails(
    bobDb.collection("gate_deliveries").doc("del-1").update({
      createdByUid: BOB_UID,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Create unit and block/unblock it
  await assertSucceeds(
    aliceDb.collection("gate_units").doc("unit-1").set({
      deliveryId: "del-1",
      externalCode: "EB-5001",
      unitType: "PALETA",
      lengthCm: 120,
      widthCm: 80,
      heightCm: 140,
      state: "IN_STAGING",
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: createdTs,
      serverUpdatedAt: createdTs,
    })
  );

  await assertSucceeds(
    bobDb.collection("gate_units").doc("unit-1").update({
      state: "BLOCKED",
      blockedReason: "Uszkodzony narożnik palety",
      blockedAt: nowMs + 2000,
      updatedAt: nowMs + 2000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid state rejected
  await assertFails(
    bobDb.collection("gate_units").doc("unit-1").update({
      state: "INVALID_STATE",
      updatedAt: nowMs + 3000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Photo metadata create & cross-user delete denial
  await assertSucceeds(
    aliceDb.collection("gate_photos").doc("photo-1").set({
      deliveryId: "del-1",
      relativePath: "gate/photos/photo-1.jpg",
      displayName: "Zdjęcie z aparatu",
      storagePath: "gate_photos/del-1/photo-1.jpg",
      syncStatus: "SYNCED",
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: createdTs,
      serverUpdatedAt: createdTs,
    })
  );
  await assertFails(bobDb.collection("gate_photos").doc("photo-1").delete());
  await assertSucceeds(aliceDb.collection("gate_photos").doc("photo-1").delete());
});

test("GATE audit & reopen history are strictly append-only and reject future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const validTs = new Date(Date.now() - 1000);
  const futureTs = new Date(Date.now() + 60000);

  await assertSucceeds(
    aliceDb.collection("gate_audit").doc("ev-1").set({
      deliveryId: "del-1",
      unitCode: "EB-5001",
      action: "UNIT_BLOCKED",
      details: "Zablokowano uszkodzoną paletę",
      createdAt: Date.now(),
      createdByUid: ALICE_UID,
      serverCreatedAt: validTs,
    })
  );

  // Cannot update or delete audit entries
  await assertFails(aliceDb.collection("gate_audit").doc("ev-1").update({ details: "Zmieniono" }));
  await assertFails(aliceDb.collection("gate_audit").doc("ev-1").delete());

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("gate_audit").doc("ev-2").set({
      action: "UNIT_BLOCKED",
      details: "Future test",
      createdAt: Date.now(),
      createdByUid: ALICE_UID,
      serverCreatedAt: futureTs,
    })
  );

  // Reopen reason < 8 chars rejected
  await assertFails(
    aliceDb.collection("gate_dispatch_reopen_history").doc("reopen-1").set({
      dispatchId: "disp-1",
      reason: "short",
      reopenedBy: "Piotr",
      previousCompletedAt: Date.now() - 5000,
      reopenedAt: Date.now(),
      createdByUid: ALICE_UID,
      serverCreatedAt: validTs,
    })
  );
});

test("GATE drivers & ramp slots: authenticated operators succeed, invalid statuses and unauthenticated fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const validTs = new Date(Date.now() - 2000);
  const nowMs = Date.now();

  await assertFails(unauthDb.collection("gate_drivers").get());

  await assertSucceeds(
    aliceDb.collection("gate_deliveries").doc("del-slot-1").set({
      reference: "AWZ-SLOT-1",
      kind: "IMPORT",
      supplier: "TransLogistics",
      plannedUnits: 10,
      alley: "AL-01",
      notes: "",
      ramp: "R-01",
      slotStartTime: nowMs + 3600000,
      slotEndTime: nowMs + 10800000,
      plannedAt: nowMs + 3600000,
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: validTs,
      serverUpdatedAt: validTs,
    })
  );

  await assertSucceeds(
    aliceDb.collection("gate_dispatches").doc("disp-slot-1").set({
      reference: "WYD-SLOT-1",
      vehicle: "DW 9988A",
      driver: "Jan Kowalski",
      ramp: "R-02",
      slotStartTime: nowMs + 3600000,
      slotEndTime: nowMs + 10800000,
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: validTs,
      serverUpdatedAt: validTs,
    })
  );

  await assertSucceeds(
    aliceDb.collection("gate_drivers").doc("drv-1").set({
      name: "Jan Kowalski",
      company: "TransPol",
      licensePlate: "DW 9988A",
      phone: "+48600100200",
      badgeNumber: "P-14",
      deliveryId: "del-slot-1",
      checkInTime: nowMs,
      status: "CHECKED_IN",
      notes: "",
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: validTs,
      serverUpdatedAt: validTs,
    })
  );

  await assertSucceeds(
    bobDb.collection("gate_drivers").doc("drv-1").update({
      status: "AT_RAMP",
      notes: "Rampa: R-01",
      updatedAt: nowMs + 1000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    bobDb.collection("gate_drivers").doc("drv-1").update({
      status: "UNKNOWN_STATUS",
      updatedAt: nowMs + 2000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(aliceDb.collection("gate_drivers").doc("drv-1").delete());
});

