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

test("Unauthenticated users cannot read or write members or history", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/members`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/history`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/members`).doc("m1").set({
      userId: ALICE_UID,
      name: "Minh Anh",
      present: true,
      dutyCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, list, update, adjust dutyCount, and delete members", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Create matching Kotlin Member payload (no @DocumentId id field, no null optional fields)
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/members`).doc("member_1").set({
      userId: ALICE_UID,
      name: "Nguyễn Minh Anh",
      note: "Ngồi bàn đầu",
      groupTag: "Tổ 1",
      present: true,
      dutyCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List matches Kotlin query: db.collection("users").document(uid).collection("members").orderBy("name")
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/members`).orderBy("name").get()
  );

  // Action 1: Edit details & attendance
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/members`).doc("member_1").update({
      name: "Nguyễn Minh Anh (Lớp phó)",
      note: "Tình nguyện tuần này",
      groupTag: "Tổ 2",
      present: false,
      updatedAt: updated,
    })
  );

  // Action 2: Confirm duty assignment (increment count + lastDutyAt)
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/members`).doc("member_1").update({
      dutyCount: 1,
      lastDutyAt: updated,
      updatedAt: updated,
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/members`).doc("member_1").update({
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/members`).doc("member_1").update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/members`).doc("member_2").set({
      userId: ALICE_UID,
      name: "Future Timestamp",
      present: true,
      dutyCount: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject @DocumentId "id" key in payload
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/members`).doc("member_3").set({
      id: "member_3",
      userId: ALICE_UID,
      name: "Has ID Field",
      present: true,
      dutyCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject negative dutyCount
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/members`).doc("member_1").update({
      dutyCount: -1,
      updatedAt: updated,
    })
  );

  // Delete succeeds
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/members`).doc("member_1").delete()
  );
});

test("Owner can create, list, and delete immutable duty history records", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/history`).doc("rec_1").set({
      userId: ALICE_UID,
      memberIds: ["member_1", "member_2"],
      memberNames: ["Minh Anh", "Quốc Bảo"],
      pickMode: "AI",
      aiPrompt: "Ưu tiên bạn lâu chưa trực",
      aiReason: "Cả hai bạn đều chưa trực lần nào nên hôm nay là lượt hoàn hảo!",
      createdAt: now,
    })
  );

  // Matches Kotlin query: .orderBy("createdAt", DESCENDING).limit(50)
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/history`).orderBy("createdAt", "desc").limit(50).get()
  );

  // History updates must be denied (immutable log)
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/history`).doc("rec_1").update({
      aiReason: "Tampered reason",
    })
  );

  // Mismatched memberIds and memberNames length must fail
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/history`).doc("rec_2").set({
      userId: ALICE_UID,
      memberIds: ["member_1"],
      memberNames: ["Minh Anh", "Quốc Bảo"],
      pickMode: "RANDOM",
      createdAt: now,
    })
  );

  // Invalid pickMode enum must fail
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/history`).doc("rec_3").set({
      userId: ALICE_UID,
      memberIds: ["member_1"],
      memberNames: ["Minh Anh"],
      pickMode: "MANUAL",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/history`).doc("rec_1").delete()
  );
});

test("Cross-user access is strictly blocked", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const past = new Date(Date.now() - 5000);
    await ctx.firestore().collection(`users/${BOB_UID}/members`).doc("bob_m1").set({
      userId: BOB_UID,
      name: "Bob Member",
      present: true,
      dutyCount: 2,
      createdAt: past,
      updatedAt: past,
    });
    await ctx.firestore().collection(`users/${BOB_UID}/history`).doc("bob_h1").set({
      userId: BOB_UID,
      memberIds: ["bob_m1"],
      memberNames: ["Bob Member"],
      pickMode: "RANDOM",
      createdAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/members`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/members`).doc("bob_m1").get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/members`).doc("bob_m1").delete());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/history`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/history`).doc("bob_h1").get());
  await assertFails(
    aliceDb.collection(`users/${BOB_UID}/members`).doc("spoofed").set({
      userId: ALICE_UID,
      name: "Spoof",
      present: true,
      dutyCount: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
