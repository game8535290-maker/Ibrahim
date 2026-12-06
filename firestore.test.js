const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_driver_123";
const BOB_UID = "bob_driver_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, now) {
  return {
    userId: uid,
    displayName: "Apex Driver",
    credits: 25000,
    xp: 0,
    selectedCarId: "starter_sports",
    graphicsQuality: "HIGH",
    masterVolume: 0.85,
    musicVolume: 0.55,
    sfxVolume: 0.9,
    controlMode: "WHEEL",
    transmissionMode: "AUTOMATIC",
    absEnabled: true,
    tcsEnabled: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validCar(uid, now) {
  return {
    userId: uid,
    modelId: "sports_gt",
    paintColor: "#E11D48",
    rimStyle: 0,
    spoilerStyle: 1,
    bodyKit: 0,
    interiorTrim: 0,
    windowTint: 1,
    neonColor: "#38BDF8",
    engineLevel: 1,
    brakesLevel: 1,
    suspensionLevel: 1,
    damage: 0.0,
    fuel: 1.0,
    odometerKm: 0.0,
    createdAt: now,
    updatedAt: now,
  };
}

function validMission(uid, now) {
  return {
    userId: uid,
    modeId: "time_trial",
    bestTimeSec: 64.5,
    stars: 3,
    completions: 1,
    createdAt: now,
    updatedAt: now,
  };
}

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

test("Unauthenticated users are denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, now)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("garage").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("missions").get());
});

test("Owner can create and update profile, garage cars, and missions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      credits: 32000,
      xp: 450,
      updatedAt: updated,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("garage").doc("starter_sports").set(validCar(ALICE_UID, created))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("garage").doc("starter_sports").update({
      paintColor: "#0EA5E9",
      windowTint: 2,
      neonColor: "#F59E0B",
      engineLevel: 2,
      fuel: 0.72,
      damage: 0.15,
      odometerKm: 12.4,
      updatedAt: updated,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("missions").doc("time_trial").set(validMission(ALICE_UID, created))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("missions").doc("time_trial").update({
      bestTimeSec: 59.8,
      completions: 2,
      updatedAt: updated,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("garage").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("missions").get());
});

test("Cross-user access and invalid/poisoned writes are rejected", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validProfile(BOB_UID, created));
    await db.collection("users").doc(BOB_UID).collection("garage").doc("bob_car").set(validCar(BOB_UID, created));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("garage").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).update({ credits: 0, updatedAt: new Date(Date.now() - 1000) }));

  // Reject ghost field ("id") or invalid color or future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("garage").doc("bad_car").set({
      ...validCar(ALICE_UID, created),
      id: "bad_car",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("garage").doc("bad_color").set({
      ...validCar(ALICE_UID, created),
      paintColor: "not-a-hex",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("garage").doc("bad_tint").set({
      ...validCar(ALICE_UID, created),
      windowTint: 9,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("garage").doc("bad_neon").set({
      ...validCar(ALICE_UID, created),
      neonColor: "BLUE",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, new Date(Date.now() + 60000)))
  );
});
