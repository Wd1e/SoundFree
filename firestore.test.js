const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

test("Unauthenticated user: cannot read or write playlists or tracks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("playlists").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("pl_1")
      .set({
        userId: ALICE_UID,
        title: "Unauthorized",
        trackCount: 0,
        createdAt: past,
        updatedAt: past,
      })
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("pl_1")
      .collection("tracks")
      .get()
  );
});

test("Owner: create playlist, rename playlist, batch-add track, toggle favorite, delete track and playlist", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const playlistRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("playlists")
    .doc("pl_1");

  // Create playlist (exact Kotlin payload: no `id`, no null `coverUrl`)
  await assertSucceeds(
    playlistRef.set({
      userId: ALICE_UID,
      title: "Избранное",
      trackCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching Kotlin repository
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .orderBy("createdAt", "desc")
      .get()
  );

  // Batch add track + update playlist trackCount & coverUrl
  const trackRef = playlistRef.collection("tracks").doc("tr_1");
  const batch = aliceDb.batch();
  batch.set(trackRef, {
    userId: ALICE_UID,
    playlistId: "pl_1",
    title: "Blinding Lights",
    artist: "The Weeknd",
    albumName: "After Hours",
    artworkUrl: "https://is1-ssl.mzstatic.com/image/thumb/600x600bb.jpg",
    durationMs: 200040,
    favorite: false,
    externalUrl: "https://music.apple.com/track/1499378607",
    sourceTrackId: "1499378607",
    createdAt: updated,
    updatedAt: updated,
  });
  batch.update(playlistRef, {
    trackCount: 1,
    coverUrl: "https://is1-ssl.mzstatic.com/image/thumb/600x600bb.jpg",
    updatedAt: updated,
  });
  await assertSucceeds(batch.commit());

  // List tracks query matching Kotlin repository
  await assertSucceeds(
    playlistRef.collection("tracks").orderBy("createdAt", "asc").get()
  );

  // Duplicate check query matching Kotlin repository
  await assertSucceeds(
    playlistRef.collection("tracks").where("sourceTrackId", "==", "1499378607").limit(1).get()
  );

  // Toggle favorite on track (partial update)
  await assertSucceeds(
    trackRef.update({
      favorite: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rename playlist (partial update)
  await assertSucceeds(
    playlistRef.update({
      title: "Ночной драйв",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Delete track and decrement trackCount
  const deleteTrackBatch = aliceDb.batch();
  deleteTrackBatch.delete(trackRef);
  deleteTrackBatch.update(playlistRef, {
    trackCount: 0,
    updatedAt: new Date(Date.now() - 300),
  });
  await assertSucceeds(deleteTrackBatch.commit());

  // Delete playlist
  await assertSucceeds(playlistRef.delete());
});

test("Cross-user isolation: Bob cannot read, create, update, or delete Alice's playlists or tracks", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const past = new Date(Date.now() - 10000);
    const db = context.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("pl_alice")
      .set({
        userId: ALICE_UID,
        title: "Alice Private",
        trackCount: 1,
        createdAt: past,
        updatedAt: past,
      });
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("pl_alice")
      .collection("tracks")
      .doc("tr_alice")
      .set({
        userId: ALICE_UID,
        playlistId: "pl_alice",
        title: "Secret Track",
        artist: "Artist",
        durationMs: 180000,
        favorite: false,
        createdAt: past,
        updatedAt: past,
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const alicePlaylistRef = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("playlists")
    .doc("pl_alice");

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("playlists").get()
  );
  await assertFails(alicePlaylistRef.get());
  await assertFails(alicePlaylistRef.update({ title: "Hijacked" }));
  await assertFails(alicePlaylistRef.delete());
  await assertFails(alicePlaylistRef.collection("tracks").get());
  await assertFails(alicePlaylistRef.collection("tracks").doc("tr_alice").delete());
});

test("Schema & anti-poisoning guards: reject extra keys, @DocumentId `id`, invalid timestamps, immutable mutations, orphaned tracks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 10000);
  const future = new Date(Date.now() + 60000);

  // Reject `@DocumentId` `id` key or ghost key on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("pl_bad_id")
      .set({
        id: "pl_bad_id",
        userId: ALICE_UID,
        title: "With ID",
        trackCount: 0,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("pl_future")
      .set({
        userId: ALICE_UID,
        title: "Future",
        trackCount: 0,
        createdAt: future,
        updatedAt: future,
      })
  );

  // Reject non-zero initial trackCount
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("pl_nonzero")
      .set({
        userId: ALICE_UID,
        title: "Fake Count",
        trackCount: 99,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Reject orphaned track (parent playlist does not exist)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("nonexistent_pl")
      .collection("tracks")
      .doc("tr_orphan")
      .set({
        userId: ALICE_UID,
        playlistId: "nonexistent_pl",
        title: "Orphan",
        artist: "Nobody",
        durationMs: 120000,
        favorite: false,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Create valid playlist then try immutable createdAt mutation & invalid track bounds
  const plRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("playlists")
    .doc("pl_valid");
  await assertSucceeds(
    plRef.set({
      userId: ALICE_UID,
      title: "Valid",
      trackCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    plRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    plRef.update({
      title: "x".repeat(101),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    plRef.collection("tracks").doc("tr_neg").set({
      userId: ALICE_UID,
      playlistId: "pl_valid",
      title: "Negative Duration",
      artist: "Artist",
      durationMs: -1,
      favorite: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});
