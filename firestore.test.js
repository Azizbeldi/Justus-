const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const EVE_UID = "eve_uid_003";
const COUPLE_ID = "couple_abc123";
const INVITE_CODE = "LOVE-82K9-PQ7X";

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

async function seedPairedCouple() {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("couples").doc(COUPLE_ID).set({
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE_UID).set({
      userId: ALICE_UID,
      coupleId: COUPLE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      displayName: "Alice",
      typing: false,
      locationSharingEnabled: false,
      activitySharingEnabled: false,
      activityMode: "OFF",
      updatedAt: past,
    });
    await db.collection("couples").doc(COUPLE_ID).collection("members").doc(BOB_UID).set({
      userId: BOB_UID,
      coupleId: COUPLE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      displayName: "Bob",
      typing: false,
      locationSharingEnabled: false,
      activitySharingEnabled: false,
      activityMode: "OFF",
      updatedAt: past,
    });
  });
}

test("Unauthenticated users are denied all access", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("couples").doc(COUPLE_ID).get());
  await assertFails(unauthDb.collection("invites").doc(INVITE_CODE).get());
});

test("User profile PII is isolated to owner only", async () => {
  const past = new Date(Date.now() - 2000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob cannot read or overwrite Alice's PII
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Love",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Create couple, generate invite, atomic partner join, and reject 3rd account", async () => {
  const past = new Date(Date.now() - 5000);
  const expires = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  // Alice creates couple + member atomically
  const createBatch = aliceDb.batch();
  createBatch.set(aliceDb.collection("couples").doc(COUPLE_ID), {
    createdBy: ALICE_UID,
    memberUids: [ALICE_UID],
    activeInviteCode: INVITE_CODE,
    createdAt: past,
    updatedAt: past,
  });
  createBatch.set(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE_UID),
    {
      userId: ALICE_UID,
      coupleId: COUPLE_ID,
      memberUids: [ALICE_UID],
      displayName: "Alice",
      typing: false,
      locationSharingEnabled: false,
      activitySharingEnabled: false,
      activityMode: "OFF",
      updatedAt: past,
    }
  );
  await assertSucceeds(createBatch.commit());

  // Alice creates single-use invite
  await assertSucceeds(
    aliceDb.collection("invites").doc(INVITE_CODE).set({
      coupleId: COUPLE_ID,
      createdBy: ALICE_UID,
      active: true,
      expiresAt: expires,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Eve cannot enumerate invites
  await assertFails(eveDb.collection("invites").get());

  // Bob redeems invite atomically in one batch
  const now = new Date(Date.now() - 500);
  const joinBatch = bobDb.batch();
  joinBatch.update(bobDb.collection("invites").doc(INVITE_CODE), {
    active: false,
    usedBy: BOB_UID,
    updatedAt: now,
  });
  joinBatch.set(
    bobDb.collection("couples").doc(COUPLE_ID),
    {
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: past,
      updatedAt: now,
    }
  );
  joinBatch.set(
    bobDb.collection("couples").doc(COUPLE_ID).collection("members").doc(BOB_UID),
    {
      userId: BOB_UID,
      coupleId: COUPLE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      displayName: "Bob",
      typing: false,
      locationSharingEnabled: false,
      activitySharingEnabled: false,
      activityMode: "OFF",
      updatedAt: now,
    }
  );
  joinBatch.update(
    bobDb.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE_UID),
    {
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: now,
    }
  );
  await assertSucceeds(joinBatch.commit());

  // Third person (Eve) is completely blocked from joining or reading
  await assertFails(eveDb.collection("couples").doc(COUPLE_ID).get());
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).update({
      memberUids: [ALICE_UID, BOB_UID, EVE_UID],
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    eveDb.collection("couples").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Filtered query by member works
  await assertSucceeds(
    bobDb.collection("couples").where("memberUids", "array-contains", BOB_UID).get()
  );
});

test("Chat messages, memories, dates, and location privacy enforced for couple only", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Alice sends chat message
  const msgRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      coupleId: COUPLE_ID,
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      body: "Missing you ❤️",
      seenByUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can read aligned list query and mark seen
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("messages").doc("msg_1").update({
      seenByUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot edit Alice's message text
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("messages").doc("msg_1").update({
      body: "Altered",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Eve cannot read or write chat messages
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("messages").doc("msg_1").get()
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("messages")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Bob cannot spoof Alice's live location
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE_UID).update({
      locationSharingEnabled: true,
      latitude: 48.8566,
      longitude: 2.3522,
      updatedAt: now,
    })
  );

  // Alice can update her own live location
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE_UID).update({
      locationSharingEnabled: true,
      latitude: 48.8566,
      longitude: 2.3522,
      locationUpdatedAt: now,
      updatedAt: now,
    })
  );

  // Memories & Dates
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("mem_1").set({
      coupleId: COUPLE_ID,
      authorUid: ALICE_UID,
      authorName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      title: "Our first coffee",
      caption: "Best rainy afternoon ever.",
      memoryType: "NOTE",
      dateMillis: Date.now() - 86400000,
      favorite: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("dates").doc("date_1").set({
      coupleId: COUPLE_ID,
      authorUid: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      title: "Our Anniversary",
      note: "Dinner under the stars",
      dateType: "ANNIVERSARY",
      targetDateMillis: Date.now() + 86400000 * 30,
      recurringYearly: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject future server timestamp
  await assertFails(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("touches").doc("touch_future").set({
      coupleId: COUPLE_ID,
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      emoji: "❤️",
      label: "Thinking of you",
      createdAt: new Date(Date.now() + 120000),
    })
  );

  // Valid love touch succeeds
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("touches").doc("touch_1").set({
      coupleId: COUPLE_ID,
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      emoji: "❤️",
      label: "Thinking of you",
      createdAt: now,
    })
  );
});
