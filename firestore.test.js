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

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("pin_directory").doc("BC123456").get());
  await assertFails(unauthDb.collection("rooms").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauthDb.collection("calls").where("participantUids", "array-contains", ALICE_UID).get());
});

test("Private users/{userId} & friends: strict PII isolation, phone/PIN registration", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      phoneNumber: "081234567890",
      beriPin: "BC88AA11",
      displayName: "Alice",
      notifyOnMusic: true,
      shareMusicStatus: true,
      chatTheme: "BERRY",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice adds Bob as a friend via PIN
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).set({
      friendUid: BOB_UID,
      friendPin: "BC99BB22",
      friendName: "Bob",
      avatarColor: "VIOLET",
      addedVia: "PIN",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("friends").get());

  // Reject cross-user read/write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("friends").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("friends").doc(ALICE_UID).set({
      friendUid: ALICE_UID,
      friendPin: "BC88AA11",
      friendName: "Self",
      avatarColor: "BERRY",
      addedVia: "PIN",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("PIN directory: exact get lookup succeeds, list scraping denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("pin_directory").doc("BC88AA11").set({
      beriPin: "BC88AA11",
      userId: ALICE_UID,
      displayName: "Alice",
      avatarColor: "BERRY",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob looks up Alice's exact PIN
  await assertSucceeds(bobDb.collection("pin_directory").doc("BC88AA11").get());
  // Bob cannot list/scrape all PINs
  await assertFails(bobDb.collection("pin_directory").get());
  // Bob cannot overwrite Alice's PIN
  await assertFails(
    bobDb.collection("pin_directory").doc("BC88AA11").update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Public profiles: nearby location updates, music status, and aligned queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      beriPin: "BC88AA11",
      displayName: "Alice",
      bio: "Suka musik indie",
      avatarColor: "BERRY",
      discoverable: true,
      online: true,
      nearbyEnabled: false,
      approxLat: 0.0,
      approxLng: 0.0,
      cityLabel: "",
      musicPlaying: false,
      musicTitle: "",
      musicArtist: "",
      musicApp: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Update nearby location
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      online: true,
      nearbyEnabled: true,
      approxLat: -6.21,
      approxLng: 106.85,
      cityLabel: "Jakarta Selatan",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Nearby query succeeds, unfiltered query fails
  await assertSucceeds(bobDb.collection("public_profiles").where("nearbyEnabled", "==", true).get());
  await assertSucceeds(bobDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(bobDb.collection("public_profiles").get());

  // Invalid latitude rejected
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      online: true,
      nearbyEnabled: true,
      approxLat: 199.0,
      approxLng: 106.85,
      cityLabel: "Invalid",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Chat rooms & messages: private membership isolation, reactions, and calls", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("dm_alice_bob").set({
      name: "Alice & Bob",
      description: "Obrolan pribadi",
      roomType: "DM",
      visibility: "PRIVATE",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      lastMessageText: "Halo Bob!",
      lastMessageSender: "Alice",
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(bobDb.collection("rooms").where("memberUids", "array-contains", BOB_UID).get());
  await assertFails(charlieDb.collection("rooms").doc("dm_alice_bob").get());

  await assertSucceeds(
    aliceDb.collection("rooms").doc("dm_alice_bob").collection("messages").doc("msg_1").set({
      roomId: "dm_alice_bob",
      senderId: ALICE_UID,
      senderName: "Alice",
      text: "Lagi dengerin lagu ini nih!",
      messageType: "MUSIC_SHARE",
      musicTitle: "Monokrom",
      musicArtist: "Tulus",
      reactionHearts: 0,
      reactionLaughs: 0,
      reactionMusic: 0,
      roomVisibility: "PRIVATE",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("rooms").doc("dm_alice_bob").collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
});
