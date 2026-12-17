const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_driver_01";
const BOB_UID = "bob_driver_02";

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

function validProfilePayload(uid, now) {
  return {
    userId: uid,
    driverName: "Apex Racer",
    credits: 25000,
    totalRaces: 0,
    totalWins: 0,
    bestLapMs: 0,
    openWorldDistanceKm: 0.0,
    bestDriftScore: 0,
    selectedVehicleId: "vortex_gtr",
    createdAt: now,
    updatedAt: now,
  };
}

function validVehiclePayload(uid, vehicleId, now) {
  return {
    userId: uid,
    vehicleId: vehicleId,
    unlocked: true,
    paintId: "rosso_corsa",
    rimId: "track_forged",
    aeroLevel: 0,
    underglowId: "none",
    engineLevel: 1,
    turboLevel: 1,
    tiresLevel: 1,
    suspensionLevel: 1,
    nitroLevel: 1,
    createdAt: now,
    updatedAt: now,
  };
}

function validRecordPayload(uid, now) {
  return {
    userId: uid,
    mode: "CIRCUIT_CAR",
    vehicleId: "vortex_gtr",
    position: 1,
    bestLapMs: 42350,
    totalTimeMs: 128400,
    topSpeedKmh: 288,
    driftScore: 4200,
    creditsEarned: 4500,
    createdAt: now,
  };
}

test("Unauthenticated user cannot read or write profiles, vehicles, or records", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, now))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vehicles").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("race_records").get()
  );
});

test("Authenticated owner can create and partially update profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      credits: 29500,
      totalRaces: 1,
      totalWins: 1,
      bestLapMs: 42350,
      selectedVehicleId: "kuroi_r1000",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated owner can create, list, customize, and upgrade garage vehicles", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicles")
      .doc("vortex_gtr")
      .set(validVehiclePayload(ALICE_UID, "vortex_gtr", created))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").get()
  );

  // Upgrade engine & paint
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicles")
      .doc("vortex_gtr")
      .update({
        paintId: "obsidian_matte",
        aeroLevel: 2,
        underglowId: "crimson",
        engineLevel: 3,
        turboLevel: 2,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject out-of-bounds upgrade level (>5)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicles")
      .doc("vortex_gtr")
      .update({
        engineLevel: 6,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject @DocumentId "id" key injection on create
  const badPayload = validVehiclePayload(ALICE_UID, "stradale_v8", created);
  badPayload.id = "stradale_v8";
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicles")
      .doc("stradale_v8")
      .set(badPayload)
  );
});

test("Authenticated owner can write and list race records, but cannot mutate them", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("race_records")
      .doc("rec_01")
      .set(validRecordPayload(ALICE_UID, created))
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("race_records")
      .orderBy("createdAt", "desc")
      .limit(20)
      .get()
  );

  // Updates to race_records are disabled
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("race_records")
      .doc("rec_01")
      .update({ position: 2 })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("race_records")
      .doc("rec_02")
      .set(validRecordPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );
});

test("Cross-user isolation prevents Bob from reading or modifying Alice data", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created))
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicles")
      .doc("vortex_gtr")
      .set(validVehiclePayload(ALICE_UID, "vortex_gtr", created))
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ credits: 999999, updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("vehicles").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicles")
      .doc("vortex_gtr")
      .update({ unlocked: false, updatedAt: new Date(Date.now() - 1000) })
  );
});
