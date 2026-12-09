const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_eng_2";
const EVE_UID = "eve_outsider_3";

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

test("Unauthenticated users cannot read or write projects or user profiles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hacker",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Atomic project creation + member isolation + invite code join verification", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // 1. Alice atomically creates project + owner member doc
  const createBatch = aliceDb.batch();
  createBatch.set(aliceDb.collection("projects").doc("proj_1"), {
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    name: "مشروع غرب غرب المنيا",
    assetKind: "road",
    crsEpsg: "EPSG:32636",
    clientName: "الريف المصرى",
    consultantName: "مكتب أ.د/ حسن مهدى للإستشارات الهندسية",
    engineerCredit: "تنفيذ م/ عمرو حسين عيسى",
    contactPhone: "01032258579",
    totalTargetLengthM: 154500,
    createdAt: now,
    updatedAt: now,
  });
  createBatch.set(
    aliceDb.collection("projects").doc("proj_1").collection("members").doc(ALICE_UID),
    {
      projectId: "proj_1",
      userId: ALICE_UID,
      memberUids: [ALICE_UID],
      role: "owner",
      displayName: "م/ عمرو عيسى",
      createdAt: now,
      updatedAt: now,
    }
  );
  await assertSucceeds(createBatch.commit());

  // 2. Eve cannot read or list Alice's project
  await assertFails(eveDb.collection("projects").doc("proj_1").get());
  await assertFails(eveDb.collection("projects").get());

  // Matches Kotlin query: collection("projects").whereArrayContains("memberUids", uid)
  await assertSucceeds(
    aliceDb.collection("projects").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // 3. Alice creates an asset & executed section
  await assertSucceeds(
    aliceDb.collection("projects").doc("proj_1").collection("assets").doc("asset_mr1").set({
      projectId: "proj_1",
      memberUids: [ALICE_UID],
      code: "MR1",
      assetKind: "road",
      targetLengthM: 7856,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("projects").doc("proj_1").collection("sections").doc("sec_1").set({
      projectId: "proj_1",
      memberUids: [ALICE_UID],
      assetId: "asset_mr1",
      assetCode: "MR1",
      companyName: "الأندلس",
      workItemKey: "form",
      fromM: 0,
      toM: 340,
      status: "done",
      workDate: "2026-07-22",
      dedupHash: "hash_12345678",
      updatedBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject ghost `id` field
  await assertFails(
    aliceDb.collection("projects").doc("proj_1").collection("sections").doc("sec_bad").set({
      id: "sec_bad",
      projectId: "proj_1",
      memberUids: [ALICE_UID],
      assetId: "asset_mr1",
      assetCode: "MR1",
      companyName: "الأندلس",
      workItemKey: "form",
      fromM: 0,
      toM: 100,
      status: "done",
      workDate: "2026-07-22",
      dedupHash: "hash_bad12345",
      updatedBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 4. Alice generates an invite code for Bob
  await assertSucceeds(
    aliceDb.collection("invite_codes").doc("ENG482").set({
      ownerId: ALICE_UID,
      projectId: "proj_1",
      projectName: "مشروع غرب غرب المنيا",
      role: "site_eng",
      label: "مهندس موقع",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can get the exact invite code by ID, cannot list all codes
  await assertSucceeds(bobDb.collection("invite_codes").doc("ENG482").get());
  await assertFails(bobDb.collection("invite_codes").get());

  // Bob joins atomically using ENG482
  const joinBatch = bobDb.batch();
  joinBatch.set(
    bobDb.collection("projects").doc("proj_1").collection("members").doc(BOB_UID),
    {
      projectId: "proj_1",
      userId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      role: "site_eng",
      inviteCode: "ENG482",
      displayName: "م/ كريم",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    }
  );
  joinBatch.update(bobDb.collection("projects").doc("proj_1"), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(joinBatch.commit());

  // Eve cannot join without a valid active invite code or escalate to owner
  const fakeJoin = eveDb.batch();
  fakeJoin.set(
    eveDb.collection("projects").doc("proj_1").collection("members").doc(EVE_UID),
    {
      projectId: "proj_1",
      userId: EVE_UID,
      memberUids: [ALICE_UID, BOB_UID, EVE_UID],
      role: "owner",
      inviteCode: "FAKECODE",
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    }
  );
  fakeJoin.update(eveDb.collection("projects").doc("proj_1"), {
    memberUids: [ALICE_UID, BOB_UID, EVE_UID],
    updatedAt: new Date(Date.now() - 500),
  });
  await assertFails(fakeJoin.commit());
});
