const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("rankings").get());
  await assertFails(unauthDb.collection("lobbies").where("privateRoom", "==", false).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("loadouts").get());
  await assertFails(
    unauthDb.collection("rankings").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "Ghost",
      rankPoints: 100,
      kills: 10,
      headshots: 2,
      bestWave: 3,
      matchesPlayed: 1,
      wins: 1,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Rankings: owner create, partial update, cross-user isolation & ghost field guard", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("rankings").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "ViperOne",
      rankPoints: 1200,
      kills: 45,
      headshots: 18,
      bestWave: 6,
      matchesPlayed: 3,
      wins: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("rankings").doc(ALICE_UID).update({
      rankPoints: 1350,
      kills: 60,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user update fails
  await assertFails(
    bobDb.collection("rankings").doc(ALICE_UID).update({
      rankPoints: 99999,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field or @DocumentId 'id' rejected
  await assertFails(
    bobDb.collection("rankings").doc(BOB_UID).set({
      id: BOB_UID,
      userId: BOB_UID,
      callsign: "Bob",
      rankPoints: 100,
      kills: 1,
      headshots: 0,
      bestWave: 1,
      matchesPlayed: 1,
      wins: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Leaderboard query aligned with rules succeeds
  await assertSucceeds(
    bobDb.collection("rankings").where("rankPoints", ">=", 0).get()
  );
});

test("Weapon loadouts: strictly owner-scoped create, update, list", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("loadouts").doc("m4a1").set({
      userId: ALICE_UID,
      weaponId: "m4a1",
      opticId: "holo_eotech",
      muzzleId: "suppressor",
      magazineId: "ext_mag",
      underbarrelId: "laser_sight",
      skinId: "crimson_outbreak",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("loadouts").doc("m4a1").update({
      skinId: "hazard_gold",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("loadouts").get()
  );

  // Bob cannot read or write Alice's loadouts
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("loadouts").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("loadouts").doc("m4a1").update({
      skinId: "hazard_gold",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Custom Lobbies, Members, Voice Packets, and Messages enforce squad isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 10000);

  // Alice creates a public lobby DZ1001
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("DZ1001").set({
      hostId: ALICE_UID,
      hostCallsign: "ViperOne",
      name: "Downtown Purge",
      roomCode: "DZ1001",
      mode: "survival",
      difficulty: "veteran",
      maxPlayers: 4,
      privateRoom: false,
      status: "waiting",
      memberUids: [ALICE_UID],
      wave: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice creates her member doc
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("DZ1001").collection("members").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "ViperOne",
      weaponId: "m4a1",
      skinId: "crimson_outbreak",
      ready: true,
      speaking: false,
      inVehicle: false,
      alive: true,
      posX: 12.5,
      posZ: 14.0,
      angle: 0.0,
      hp: 100,
      kills: 0,
      score: 0,
      squadUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Public lobby query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("lobbies").where("privateRoom", "==", false).get()
  );
  await assertFails(bobDb.collection("lobbies").get());

  // Bob joins DZ1001
  await assertSucceeds(
    bobDb.collection("lobbies").doc("DZ1001").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 4000),
    })
  );

  // Bob writes his member doc, voice packet, and chat message
  await assertSucceeds(
    bobDb.collection("lobbies").doc("DZ1001").collection("members").doc(BOB_UID).set({
      userId: BOB_UID,
      callsign: "Reaper",
      weaponId: "spas12",
      skinId: "arctic_ops",
      ready: true,
      speaking: true,
      inVehicle: true,
      alive: true,
      posX: 14.0,
      posZ: 15.0,
      angle: 1.57,
      hp: 100,
      kills: 2,
      score: 250,
      squadUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("lobbies").doc("DZ1001").collection("voice").doc(BOB_UID).set({
      userId: BOB_UID,
      callsign: "Reaper",
      seq: 1,
      audioBase64: "AAAA",
      squadUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("lobbies").doc("DZ1001").collection("messages").doc("msg_1").set({
      userId: BOB_UID,
      callsign: "Reaper",
      text: "Grab the SUV on Main St!",
      squadUids: [ALICE_UID, BOB_UID],
      createdAt: now,
    })
  );

  // Alice can query squad members, voice, and messages via array-contains
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("DZ1001").collection("members").where("squadUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("DZ1001").collection("voice").where("squadUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("DZ1001").collection("messages").where("squadUids", "array-contains", ALICE_UID).get()
  );

  // Outsider Charlie cannot list unfiltered, snoop Alice's squad, or read member/voice docs
  await assertFails(
    charlieDb.collection("lobbies").doc("DZ1001").collection("members").get()
  );
  await assertFails(
    charlieDb.collection("lobbies").doc("DZ1001").collection("members").where("squadUids", "array-contains", ALICE_UID).get()
  );
  const charlieSnap = await assertSucceeds(
    charlieDb.collection("lobbies").doc("DZ1001").collection("members").where("squadUids", "array-contains", CHARLIE_UID).get()
  );
  if (!charlieSnap.empty) throw new Error("Outsider should receive 0 docs");
  await assertFails(
    charlieDb.collection("lobbies").doc("DZ1001").collection("members").doc(BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("lobbies").doc("DZ1001").collection("voice").doc(BOB_UID).get()
  );

  // Non-host Bob cannot start match; Host Alice can start and finish match, after which updates lock
  await assertFails(
    bobDb.collection("lobbies").doc("DZ1001").update({
      status: "playing",
      wave: 1,
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("DZ1001").update({
      status: "playing",
      wave: 2,
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("lobbies").doc("DZ1001").update({
      status: "finished",
      wave: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Terminal lock rejects further updates
  await assertFails(
    aliceDb.collection("lobbies").doc("DZ1001").update({
      status: "playing",
      wave: 3,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
