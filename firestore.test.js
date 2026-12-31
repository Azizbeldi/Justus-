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
  await assertFails(unauthDb.collection("couples").doc(COUPLE_ID).collection("calls").get());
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

  // Alice creates couple + member + invite atomically in one batch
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
  createBatch.set(aliceDb.collection("invites").doc(INVITE_CODE), {
    coupleId: COUPLE_ID,
    createdBy: ALICE_UID,
    active: true,
    expiresAt: expires,
    createdAt: past,
    updatedAt: past,
  });
  await assertSucceeds(createBatch.commit());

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

test("Chat, memories with source, mood check-in, custom space, and daily prompts enforced", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Space title & motto customization
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).update({
      spaceTitle: "Alice & Bob Cozy Nest",
      spaceMotto: "Always on the same team ♥",
      updatedAt: now,
    })
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).update({
      spaceTitle: "Hacked",
      updatedAt: now,
    })
  );

  // Mood check-in
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE_UID).update({
      moodEmoji: "🥰",
      moodLabel: "Missing you",
      moodUpdatedAt: now,
      updatedAt: now,
    })
  );

  // Alice sends love note message
  const msgRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      coupleId: COUPLE_ID,
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "LOVE_NOTE",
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

  // Memory saved automatically from chat with source + sourceRefId
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("chat_msg_1").set({
      coupleId: COUPLE_ID,
      authorUid: ALICE_UID,
      authorName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      title: "Love note from chat",
      caption: "Missing you ❤️",
      memoryType: "NOTE",
      dateMillis: Date.now() - 1000,
      favorite: false,
      source: "CHAT_AUTO",
      sourceRefId: "msg_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid memory source rejected
  await assertFails(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("bad_mem").set({
      coupleId: COUPLE_ID,
      authorUid: ALICE_UID,
      authorName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      title: "Bad source",
      caption: "Test",
      memoryType: "NOTE",
      dateMillis: Date.now() - 1000,
      favorite: false,
      source: "UNKNOWN_SOURCE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Daily prompt answer create, query, and update
  const promptRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("prompts").doc("p1_alice");
  await assertSucceeds(
    promptRef.set({
      coupleId: COUPLE_ID,
      authorUid: ALICE_UID,
      authorName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      promptKey: "2026-12-27_0",
      questionText: "What made you smile today?",
      answerText: "Your good morning message!",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("prompts")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("prompts").doc("p1_alice").update({
      answerText: "Spoofed",
      updatedAt: now,
    })
  );
});

test("WebRTC call signaling, ICE candidates, screen sharing, and terminal lock enforced", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  const callRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_1");
  await assertSucceeds(
    callRef.set({
      coupleId: COUPLE_ID,
      callerUid: ALICE_UID,
      callerName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      callType: "VIDEO",
      status: "RINGING",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      offerSeq: 1,
      answerSeq: 0,
      audioMutedUids: [],
      cameraMutedUids: [],
      recordingConsentUids: [],
      recordingActive: false,
      liveReactionSeq: 0,
      durationSec: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Eve cannot read calls or inject ICE candidates
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_1").get()
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_1")
      .collection("candidates").doc("cand_eve").set({
        coupleId: COUPLE_ID,
        callId: "call_1",
        senderUid: EVE_UID,
        memberUids: [ALICE_UID, BOB_UID, EVE_UID],
        sdpMid: "0",
        sdpMLineIndex: 0,
        sdp: "candidate:1 1 udp 1234 1.2.3.4 5000 typ host",
        createdAt: now,
      })
  );

  // Bob answers call, toggles screen share & mutual consent, sends ICE candidate, sends reaction
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_1").update({
      status: "ACTIVE",
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      answerSeq: 1,
      screenSharingUid: BOB_UID,
      recordingConsentUids: [BOB_UID],
      liveReactionEmoji: "❤️",
      liveReactionSenderUid: BOB_UID,
      liveReactionSeq: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_1")
      .collection("candidates").doc("cand_bob_1").set({
        coupleId: COUPLE_ID,
        callId: "call_1",
        senderUid: BOB_UID,
        memberUids: [ALICE_UID, BOB_UID],
        sdpMid: "0",
        sdpMLineIndex: 0,
        sdp: "candidate:1 1 udp 2122260223 192.168.1.2 54321 typ host",
        createdAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_1")
      .collection("candidates").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Alice ends call (terminal state)
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_1").update({
      status: "ENDED",
      endedByUid: ALICE_UID,
      durationSec: 42,
      recordingActive: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Terminal state lock prevents post-end mutations
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_1").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Now playing music, shared doodles widget, and real-time mini-games enforced", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Now playing music metadata on member
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE_UID).update({
      nowPlayingTitle: "Lover",
      nowPlayingArtist: "Taylor Swift",
      nowPlayingApp: "Spotify",
      nowPlayingUpdatedAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE_UID).update({
      nowPlayingTitle: "Spoofed",
      updatedAt: now,
    })
  );

  // Shared doodle widget canvas create, update by partner, block Eve
  const doodleRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("doodles").doc("latest");
  await assertSucceeds(
    doodleRef.set({
      coupleId: COUPLE_ID,
      authorUid: ALICE_UID,
      authorName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      imageBase64: "iVBORw0KGgo=",
      noteText: "Miss you!",
      bgHex: "#FFF0F5",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("doodles").doc("latest").update({
      authorUid: BOB_UID,
      authorName: "Bob",
      noteText: "Miss you too ♥",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("doodles").doc("latest").get()
  );

  // Real-time mini-games create, move update, block Eve
  const gameRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("games").doc("tic_tac_toe");
  await assertSucceeds(
    gameRef.set({
      coupleId: COUPLE_ID,
      creatorUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      gameType: "TIC_TAC_TOE",
      status: "ACTIVE",
      boardState: "_________",
      turnUid: ALICE_UID,
      promptIndex: 0,
      round: 1,
      creatorWins: 0,
      partnerWins: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("games").doc("tic_tac_toe").update({
      boardState: "X___O____",
      turnUid: ALICE_UID,
      lastMoveByUid: BOB_UID,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("games").doc("tic_tac_toe").get()
  );
});

test("Couple members can read non-existent subcollection docs before create while outsiders are denied", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  // Member checks existence before first write (must succeed, not PERMISSION_DENIED)
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("doodles").doc("latest").get()
  );
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("games").doc("tic_tac_toe").get()
  );
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("prompts").doc("daily_alice").get()
  );
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("call_auto_1").get()
  );

  // Outsider is still denied even when doc does not exist
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("doodles").doc("latest").get()
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("games").doc("tic_tac_toe").get()
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("prompts").doc("daily_alice").get()
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("call_auto_1").get()
  );
});

test("VIDEO memories and chunked media subcollection enforce couple membership", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  const memRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("vid_mem_1");
  await assertSucceeds(
    memRef.set({
      coupleId: COUPLE_ID,
      authorUid: ALICE_UID,
      authorName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      title: "Beach sunset clip",
      caption: "Best evening ever",
      memoryType: "VIDEO",
      thumbnailBase64: "iVBORw0KGgo=",
      mediaMimeType: "video/mp4",
      chunkCount: 2,
      durationSec: 42,
      dateMillis: Date.now() - 1000,
      favorite: false,
      source: "MANUAL",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    memRef.collection("chunks").doc("chunk_0").set({
      coupleId: COUPLE_ID,
      memoryId: "vid_mem_1",
      chunkIndex: 0,
      memberUids: [ALICE_UID, BOB_UID],
      data: "AAAAIGZ0eXBpc29t",
      createdAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("vid_mem_1")
      .collection("chunks").where("memberUids", "array-contains", BOB_UID).get()
  );

  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("vid_mem_1")
      .collection("chunks").doc("chunk_0").get()
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("vid_mem_1")
      .collection("chunks").doc("chunk_1").set({
        coupleId: COUPLE_ID,
        memoryId: "vid_mem_1",
        chunkIndex: 1,
        memberUids: [ALICE_UID, BOB_UID, EVE_UID],
        data: "hacked",
        createdAt: now,
      })
  );

  // Mismatched chunk document ID rejected
  await assertFails(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("vid_mem_1")
      .collection("chunks").doc("wrong_id").set({
        coupleId: COUPLE_ID,
        memoryId: "vid_mem_1",
        chunkIndex: 1,
        memberUids: [ALICE_UID, BOB_UID],
        data: "AAAA",
        createdAt: now,
      })
  );
});

test("Tightened rules block spoofed receipts, unilateral recording, call actor spoofing, and game creator overwrite", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Cannot spoof partner read receipt at message creation
  await assertFails(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("messages").doc("spoof_msg").set({
      coupleId: COUPLE_ID,
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      body: "Hi",
      seenByUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid message create, then Bob cannot remove Alice's read receipt
  const msgRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("messages").doc("real_msg");
  await assertSucceeds(
    msgRef.set({
      coupleId: COUPLE_ID,
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      body: "Hi",
      seenByUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("messages").doc("real_msg").update({
      seenByUids: [BOB_UID],
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Cannot set favorite=true on memory creation
  await assertFails(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("memories").doc("fav_spoof").set({
      coupleId: COUPLE_ID,
      authorUid: ALICE_UID,
      authorName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      title: "Test",
      caption: "Test",
      memoryType: "NOTE",
      dateMillis: Date.now() - 1000,
      favorite: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Call mutual recording consent + actor spoofing checks
  const callRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_sec");
  await assertSucceeds(
    callRef.set({
      coupleId: COUPLE_ID,
      callerUid: ALICE_UID,
      callerName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      callType: "AUDIO",
      status: "RINGING",
      offerSeq: 1,
      answerSeq: 0,
      audioMutedUids: [],
      cameraMutedUids: [ALICE_UID],
      recordingConsentUids: [],
      recordingActive: false,
      liveReactionSeq: 0,
      durationSec: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Unilateral recordingActive=true denied
  await assertFails(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_sec").update({
      recordingConsentUids: [ALICE_UID],
      recordingActive: true,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  // Spoofed liveReactionSenderUid denied
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_sec").update({
      liveReactionEmoji: "❤️",
      liveReactionSenderUid: ALICE_UID,
      liveReactionSeq: 1,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  // Mutual consent recordingActive=true allowed
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("calls").doc("call_sec").update({
      recordingConsentUids: [ALICE_UID, BOB_UID],
      recordingActive: true,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Games creatorUid immutability and lastMoveByUid anti-spoof
  const gameRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("games").doc("tic_tac_toe");
  await assertSucceeds(
    gameRef.set({
      coupleId: COUPLE_ID,
      creatorUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      gameType: "TIC_TAC_TOE",
      status: "ACTIVE",
      boardState: "_________",
      turnUid: ALICE_UID,
      promptIndex: 0,
      round: 1,
      creatorWins: 0,
      partnerWins: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("games").doc("tic_tac_toe").update({
      creatorUid: BOB_UID,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("games").doc("tic_tac_toe").update({
      lastMoveByUid: ALICE_UID,
      boardState: "X________",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Solo space deletion and switching into partner space both succeed while outsiders are blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 1000);
  const expiresAt = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000);

  // Seed Alice and Bob profiles + solo spaces + invites
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID, email: "alice@example.com", displayName: "Alice", coupleId: "solo_alice", createdAt: now, updatedAt: now,
    });
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID, email: "bob@example.com", displayName: "Bob", coupleId: "solo_bob", createdAt: now, updatedAt: now,
    });
    await db.collection("couples").doc("solo_alice").set({
      createdBy: ALICE_UID, memberUids: [ALICE_UID], activeInviteCode: "LOVE-AAAA-1111", createdAt: now, updatedAt: now,
    });
    await db.collection("couples").doc("solo_alice").collection("members").doc(ALICE_UID).set({
      userId: ALICE_UID, coupleId: "solo_alice", memberUids: [ALICE_UID], displayName: "Alice",
      typing: false, locationSharingEnabled: false, activitySharingEnabled: false, activityMode: "OFF", updatedAt: now,
    });
    await db.collection("invites").doc("LOVE-AAAA-1111").set({
      coupleId: "solo_alice", createdBy: ALICE_UID, active: true, expiresAt, createdAt: now, updatedAt: now,
    });

    await db.collection("couples").doc("solo_bob").set({
      createdBy: BOB_UID, memberUids: [BOB_UID], activeInviteCode: "LOVE-BBBB-2222", createdAt: now, updatedAt: now,
    });
    await db.collection("couples").doc("solo_bob").collection("members").doc(BOB_UID).set({
      userId: BOB_UID, coupleId: "solo_bob", memberUids: [BOB_UID], displayName: "Bob",
      typing: false, locationSharingEnabled: false, activitySharingEnabled: false, activityMode: "OFF", updatedAt: now,
    });
    await db.collection("invites").doc("LOVE-BBBB-2222").set({
      coupleId: "solo_bob", createdBy: BOB_UID, active: true, expiresAt, createdAt: now, updatedAt: now,
    });
  });

  // Eve cannot delete Alice's or Bob's solo space
  await assertFails(eveDb.collection("couples").doc("solo_alice").delete());
  await assertFails(eveDb.collection("invites").doc("LOVE-BBBB-2222").delete());

  // Bob joins Alice's space atomically via LOVE-AAAA-1111
  const joinBatch = bobDb.batch();
  joinBatch.update(bobDb.collection("invites").doc("LOVE-AAAA-1111"), {
    active: false, usedBy: BOB_UID, updatedAt: now,
  });
  joinBatch.set(bobDb.collection("couples").doc("solo_alice"), {
    createdBy: ALICE_UID, memberUids: [ALICE_UID, BOB_UID], createdAt: now, updatedAt: now,
  });
  joinBatch.set(bobDb.collection("couples").doc("solo_alice").collection("members").doc(BOB_UID), {
    userId: BOB_UID, coupleId: "solo_alice", memberUids: [ALICE_UID, BOB_UID], displayName: "Bob",
    typing: false, locationSharingEnabled: false, activitySharingEnabled: false, activityMode: "OFF", updatedAt: now,
  });
  joinBatch.update(bobDb.collection("couples").doc("solo_alice").collection("members").doc(ALICE_UID), {
    memberUids: [ALICE_UID, BOB_UID], updatedAt: now,
  });
  joinBatch.update(bobDb.collection("users").doc(BOB_UID), {
    coupleId: "solo_alice", updatedAt: now,
  });
  await assertSucceeds(joinBatch.commit());

  // Bob cleans up his own old solo space (queries own invites + deletes invite, member, solo couple)
  const bobInvites = await assertSucceeds(
    bobDb.collection("invites").where("createdBy", "==", BOB_UID).get()
  );
  const cleanupBatch = bobDb.batch();
  bobInvites.docs.filter((d) => d.data().coupleId === "solo_bob").forEach((d) => cleanupBatch.delete(d.ref));
  cleanupBatch.delete(bobDb.collection("couples").doc("solo_bob").collection("members").doc(BOB_UID));
  cleanupBatch.delete(bobDb.collection("couples").doc("solo_bob"));
  await assertSucceeds(cleanupBatch.commit());

  // Once paired (2/2), neither Alice nor Bob can delete the shared couple doc
  await assertFails(aliceDb.collection("couples").doc("solo_alice").delete());
  await assertFails(bobDb.collection("couples").doc("solo_alice").delete());
});

test("Watch & Listen Party room, live chat, anti-spoof, and enriched now-playing enforced", async () => {
  await seedPairedCouple();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Enriched now-playing metadata (package + position + duration)
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE_UID).update({
      nowPlayingTitle: "Sunset Lover",
      nowPlayingArtist: "Petit Biscuit",
      nowPlayingApp: "Spotify",
      nowPlayingPackage: "com.spotify.music",
      nowPlayingPositionMs: 42000,
      nowPlayingDurationMs: 210000,
      nowPlayingUpdatedAt: now,
      updatedAt: now,
    })
  );
  // Out-of-range duration rejected
  await assertFails(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("members").doc(ALICE_UID).update({
      nowPlayingDurationMs: 999999999,
      updatedAt: now,
    })
  );

  // Outsider denied even when room does not exist
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").get()
  );
  // Member can read non-existent room doc
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").get()
  );

  // Alice creates a synced YouTube watch party room
  const roomRef = aliceDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room");
  await assertSucceeds(
    roomRef.set({
      coupleId: COUPLE_ID,
      hostUid: ALICE_UID,
      hostName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      sourceType: "YOUTUBE",
      mediaUrl: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
      mediaId: "dQw4w9WgXcQ",
      title: "Movie night trailer",
      appName: "YouTube",
      packageName: "com.google.android.youtube",
      playbackState: "PLAYING",
      positionMs: 0,
      durationMs: 212000,
      lastActionByUid: ALICE_UID,
      lastActionSeq: 1,
      reactionSeq: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can pause/seek and send an emoji reaction as himself
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").update({
      playbackState: "PAUSED",
      positionMs: 35000,
      lastActionByUid: BOB_UID,
      lastActionSeq: 2,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").update({
      reactionEmoji: "🍿",
      reactionSenderUid: BOB_UID,
      reactionSeq: 1,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Anti-spoof: Bob cannot forge lastActionByUid or reactionSenderUid as Alice
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").update({
      playbackState: "PLAYING",
      positionMs: 40000,
      lastActionByUid: ALICE_UID,
      lastActionSeq: 3,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").update({
      reactionEmoji: "❤️",
      reactionSenderUid: ALICE_UID,
      reactionSeq: 2,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Outsider Eve cannot read or write the room
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").get()
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").delete()
  );

  // Watch Party Live Chat create, list query, and outsider block
  const chatRef = bobDb.collection("couples").doc(COUPLE_ID).collection("watchPartyChat").doc("c1");
  await assertSucceeds(
    chatRef.set({
      coupleId: COUPLE_ID,
      senderUid: BOB_UID,
      senderName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      body: "Grabbing popcorn right now!",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("watchPartyChat")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    eveDb.collection("couples").doc(COUPLE_ID).collection("watchPartyChat").doc("c1").get()
  );
  // Spoofed chat sender denied
  await assertFails(
    bobDb.collection("couples").doc(COUPLE_ID).collection("watchPartyChat").doc("c_spoof").set({
      coupleId: COUPLE_ID,
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      body: "Fake!",
      createdAt: now,
    })
  );

  // Two-sided control: Bob switches Alice's YouTube room to a Netflix link
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").update({
      hostUid: BOB_UID,
      hostName: "Bob",
      sourceType: "EXTERNAL_APP",
      title: "Netflix Movie",
      appName: "Netflix",
      packageName: "com.netflix.mediaclient",
      mediaUrl: "https://www.netflix.com/watch/80057281",
      playbackState: "PAUSED",
      positionMs: 0,
      durationMs: 0,
      lastActionByUid: BOB_UID,
      lastActionSeq: 4,
      updatedAt: new Date(Date.now() - 150),
    })
  );

  // Two-sided control: Alice triggers 3-2-1 sync countdown on Bob's Netflix room
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").update({
      playbackState: "PLAYING",
      positionMs: 0,
      countdownAtMs: Date.now() + 3500,
      lastActionByUid: ALICE_UID,
      lastActionSeq: 5,
      updatedAt: new Date(Date.now() - 120),
    })
  );

  // Two-sided control: Alice switches to a Spotify link, then Bob takes back control with YouTube Music
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").update({
      hostUid: ALICE_UID,
      hostName: "Alice",
      sourceType: "EXTERNAL_APP",
      title: "Our Song",
      appName: "Spotify",
      packageName: "com.spotify.music",
      mediaUrl: "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC",
      playbackState: "PAUSED",
      positionMs: 0,
      durationMs: 210000,
      lastActionByUid: ALICE_UID,
      lastActionSeq: 6,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertSucceeds(
    bobDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").update({
      hostUid: BOB_UID,
      hostName: "Bob",
      sourceType: "YOUTUBE",
      title: "Late Night Vibes",
      appName: "YouTube Music",
      packageName: "com.google.android.apps.youtube.music",
      mediaUrl: "https://music.youtube.com/watch?v=jfKfPfyJRdk",
      mediaId: "jfKfPfyJRdk",
      playbackState: "PLAYING",
      positionMs: 12000,
      durationMs: 0,
      lastActionByUid: BOB_UID,
      lastActionSeq: 7,
      updatedAt: new Date(Date.now() - 80),
    })
  );

  // Member can end party (delete room & chat)
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("watchParty").doc("room").delete()
  );
  await assertSucceeds(
    aliceDb.collection("couples").doc(COUPLE_ID).collection("watchPartyChat").doc("c1").delete()
  );
});
