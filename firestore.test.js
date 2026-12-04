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
const MALLORY_UID = "mallory_uid_003";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const pastTime = (offsetMs = 2000) => new Date(Date.now() - offsetMs);
const futureTime = () => new Date(Date.now() + 60000);

const validSalt = "AAAAAAAAAAAAAAAAAAAAAA==";
const validKeyCheckCipher = "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB";
const validIv = "CCCCCCCCCCCCCCCC";
const validCiphertext = "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDD";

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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("spaces").get());
  await assertFails(unauthDb.collection("invites").doc("BOO12345").get());
  await assertFails(
    unauthDb.collection("spaces").doc("space_1").collection("items").get()
  );
});

test("User profiles enforce strict owner-only CRUD and schema bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastTime();

  // Valid create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid partial update adding activeSpaceId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeSpaceId: "space_1",
      updatedAt: pastTime(500),
    })
  );

  // Reject ghost field (Shadow Update test)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );

  // Reject cross-user read/write and collection list
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());
});

test("CoupleSpace creation, atomic invite, partner join, and 3rd-party lockout", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const malloryDb = testEnv.authenticatedContext(MALLORY_UID).firestore();
  const now = pastTime(5000);

  // Alice creates space + invite atomically in a batch (matches Kotlin SpaceRepository.createSpace)
  const createBatch = aliceDb.batch();
  createBatch.set(aliceDb.collection("spaces").doc("space_1"), {
    name: "Alice & Bob",
    creatorUid: ALICE_UID,
    memberUids: [ALICE_UID],
    memberNames: { [ALICE_UID]: "Alice" },
    inviteCode: "BOO88421",
    keySalt: validSalt,
    keyCheckCiphertext: validKeyCheckCipher,
    keyCheckIv: validIv,
    createdAt: now,
    updatedAt: now,
  });
  createBatch.set(aliceDb.collection("invites").doc("BOO88421"), {
    spaceId: "space_1",
    spaceName: "Alice & Bob",
    creatorUid: ALICE_UID,
    creatorName: "Alice",
    keySalt: validSalt,
    keyCheckCiphertext: validKeyCheckCipher,
    keyCheckIv: validIv,
    active: true,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(createBatch.commit());

  // Invites cannot be listed/enumerated
  await assertFails(bobDb.collection("invites").get());

  // Bob can look up the specific invite code
  await assertSucceeds(bobDb.collection("invites").doc("BOO88421").get());

  // Mallory cannot read Alice's space
  await assertFails(malloryDb.collection("spaces").doc("space_1").get());

  // Unfiltered list on spaces fails; filtered whereArrayContains succeeds
  await assertFails(aliceDb.collection("spaces").get());
  await assertSucceeds(
    aliceDb
      .collection("spaces")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Bob joins space_1 and closes the invite atomically in a batch
  const joinBatch = bobDb.batch();
  joinBatch.update(bobDb.collection("spaces").doc("space_1"), {
    memberUids: [ALICE_UID, BOB_UID],
    memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
    updatedAt: pastTime(2000),
  });
  joinBatch.update(bobDb.collection("invites").doc("BOO88421"), {
    active: false,
    updatedAt: pastTime(2000),
  });
  await assertSucceeds(joinBatch.commit());

  // Invite is terminal once active == false (cannot be reopened)
  await assertFails(
    aliceDb.collection("invites").doc("BOO88421").update({
      active: true,
      updatedAt: pastTime(500),
    })
  );

  // Mallory can NEVER join a 2-person couple space
  await assertFails(
    malloryDb.collection("spaces").doc("space_1").update({
      memberUids: [ALICE_UID, BOB_UID, MALLORY_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [MALLORY_UID]: "Mallory" },
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    malloryDb.collection("spaces").doc("space_1").update({
      memberUids: [ALICE_UID, MALLORY_UID],
      memberNames: { [ALICE_UID]: "Alice", [MALLORY_UID]: "Mallory" },
      updatedAt: pastTime(500),
    })
  );
});

test("EncryptedMemory CRUD, reactions, membership backfill, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const malloryDb = testEnv.authenticatedContext(MALLORY_UID).firestore();
  const now = pastTime(5000);

  // Seed paired space
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("spaces").doc("space_1").set({
      name: "Alice & Bob",
      creatorUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      inviteCode: "BOO88421",
      keySalt: validSalt,
      keyCheckCiphertext: validKeyCheckCipher,
      keyCheckIv: validIv,
      createdAt: now,
      updatedAt: now,
    });
  });

  // Alice creates an encrypted note (no `id` field, optional `reaction` omitted)
  await assertSucceeds(
    aliceDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .doc("item_1")
      .set({
        type: "NOTE",
        senderUid: ALICE_UID,
        senderName: "Alice",
        memberUids: [ALICE_UID, BOB_UID],
        ciphertext: validCiphertext,
        iv: validIv,
        pinned: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Rejects `@DocumentId` `id` field inside body and rejects future timestamps
  await assertFails(
    aliceDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .doc("item_bad_id")
      .set({
        id: "item_bad_id",
        type: "NOTE",
        senderUid: ALICE_UID,
        senderName: "Alice",
        memberUids: [ALICE_UID, BOB_UID],
        ciphertext: validCiphertext,
        iv: validIv,
        pinned: false,
        createdAt: now,
        updatedAt: now,
      })
  );
  await assertFails(
    aliceDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .doc("item_future")
      .set({
        type: "PHOTO",
        senderUid: ALICE_UID,
        senderName: "Alice",
        memberUids: [ALICE_UID, BOB_UID],
        ciphertext: validCiphertext,
        iv: validIv,
        pinned: false,
        createdAt: futureTime(),
        updatedAt: futureTime(),
      })
  );

  // Bob queries items using Kotlin query filter (whereArrayContains)
  await assertSucceeds(
    bobDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );

  // Unfiltered items list fails
  await assertFails(
    bobDb.collection("spaces").doc("space_1").collection("items").get()
  );

  // Bob can react & pin Alice's memory, but CANNOT tamper with Alice's ciphertext or delete Alice's item
  await assertSucceeds(
    bobDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .doc("item_1")
      .update({
        reaction: "❤️",
        pinned: true,
        updatedAt: pastTime(1000),
      })
  );
  await assertFails(
    bobDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .doc("item_1")
      .update({
        ciphertext: "TAMPERED_CIPHERTEXT_1234567890",
        iv: validIv,
        updatedAt: pastTime(1000),
      })
  );
  await assertFails(
    bobDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .doc("item_1")
      .delete()
  );

  // Mallory cannot read, list, or create items in space_1
  await assertFails(
    malloryDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .doc("item_1")
      .get()
  );
  await assertFails(
    malloryDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  const malloryOwnSnap = await assertSucceeds(
    malloryDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .where("memberUids", "array-contains", MALLORY_UID)
      .get()
  );
  if (malloryOwnSnap.size !== 0) {
    throw new Error("Expected Mallory to see 0 items in space_1");
  }
  await assertFails(
    malloryDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .doc("item_mallory")
      .set({
        type: "NOTE",
        senderUid: MALLORY_UID,
        senderName: "Mallory",
        memberUids: [ALICE_UID, BOB_UID],
        ciphertext: validCiphertext,
        iv: validIv,
        pinned: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Alice can delete her own item
  await assertSucceeds(
    aliceDb
      .collection("spaces")
      .doc("space_1")
      .collection("items")
      .doc("item_1")
      .delete()
  );
});
