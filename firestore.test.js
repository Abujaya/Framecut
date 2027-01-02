const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_framecut_1";
const BOB_UID = "bob_framecut_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validCreatePayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Neon Street Reel",
    aspectRatio: "9:16",
    filterPreset: "CINEMATIC",
    brightness: 0.02,
    contrast: 1.15,
    saturation: 1.05,
    playbackSpeed: 1.0,
    durationMs: 15000,
    trimStartMs: 0,
    trimEndMs: 12000,
    captionStyle: "BOLD_POP",
    captionPosition: "BOTTOM",
    watermarkText: "@framecut",
    watermarkPosition: "BOTTOM_RIGHT",
    watermarkOpacity: 0.75,
    musicMood: "Lo-fi synth 110 BPM",
    aiLanguage: "id-ID",
    aiSummary: "High-energy opening reel.",
    aiHook: "Jangan lewatkan momen ini!",
    voiceoverScript: "Ini adalah contoh narasi.",
    templateBackdropResName: "city",
    captions: [{ id: "c1", startMs: 0, endMs: 2500, text: "Halo dunia", highlight: true }],
    aiCutSuggestions: [{ id: "k1", label: "Hook", startMs: 0, endMs: 3000, reason: "Strong opening", energyScore: 9 }],
    storyboardShots: [],
    createdAt: past,
    updatedAt: past,
    ...overrides,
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

test("Unauthenticated user cannot read or write cloud projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ref = unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(ref.get());
  await assertFails(ref.set(validCreatePayload(ALICE_UID)));
});

test("Owner can create, read, list, partially update, and delete valid cloud project", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("projects");
  const ref = col.doc("proj-123");

  // Empty list works safely without referencing resource.data
  await assertSucceeds(col.get());

  // Valid create payload (no @DocumentId `id` field)
  await assertSucceeds(ref.set(validCreatePayload(ALICE_UID)));

  // Read & list
  await assertSucceeds(ref.get());
  await assertSucceeds(col.get());

  // Partial update preserves createdAt and userId
  await assertSucceeds(
    ref.update({
      title: "Neon Street Reel v2",
      filterPreset: "TEAL_ORANGE",
      trimEndMs: 10000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Delete
  await assertSucceeds(ref.delete());
});

test("Cross-user access is completely blocked", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .set(validCreatePayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobCol = aliceDb.collection("users").doc(BOB_UID).collection("projects");
  const bobRef = bobCol.doc("bob_proj");

  await assertFails(bobCol.get());
  await assertFails(bobRef.get());
  await assertFails(bobRef.update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobRef.delete());
});

test("Schema validation rejects ghost fields, id field, future timestamps, bad IDs, and immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("projects");

  // Reject ghost field
  await assertFails(
    col.doc("proj_ghost").set(validCreatePayload(ALICE_UID, { isAdmin: true }))
  );

  // Reject explicit `id` field (conflicts with @DocumentId)
  await assertFails(
    col.doc("proj_id").set(validCreatePayload(ALICE_UID, { id: "proj_id" }))
  );

  // Reject future timestamp
  await assertFails(
    col.doc("proj_future").set(validCreatePayload(ALICE_UID, { updatedAt: new Date(Date.now() + 60000) }))
  );

  // Reject oversized title
  await assertFails(
    col.doc("proj_long").set(validCreatePayload(ALICE_UID, { title: "A".repeat(121) }))
  );

  // Reject invalid enum value
  await assertFails(
    col.doc("proj_enum").set(validCreatePayload(ALICE_UID, { filterPreset: "INVALID_FILTER" }))
  );

  // Reject invalid document ID characters
  await assertFails(
    col.doc("bad id!").set(validCreatePayload(ALICE_UID))
  );

  // Reject spoofed userId
  await assertFails(
    col.doc("proj_spoof").set(validCreatePayload(BOB_UID))
  );

  // Create valid doc then test immutable createdAt & userId mutations
  const validRef = col.doc("proj_imm");
  await assertSucceeds(validRef.set(validCreatePayload(ALICE_UID)));
  await assertFails(
    validRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    validRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
