const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_parent_123";
const BOB_UID = "bob_student_456";
const CHARLIE_UID = "charlie_outsider_789";
const FAMILY_ID = "fam_abc123";
const INVITE_CODE = "STM492";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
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

async function seedFamilyWithAlice() {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastTime();
  await assertSucceeds(
    aliceDb.collection("families").doc(FAMILY_ID).set({
      familyName: "Patel Family",
      studentName: "Aarav",
      inviteCode: INVITE_CODE,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID],
      parentPinHash: "03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4",
      parentalControlEnabled: true,
      studyLockActive: false,
      schoolStartMinutes: 480,
      schoolEndMinutes: 900,
      schoolDaysMask: 31,
      autoLockDuringSchool: true,
      defaultStudyMinutes: 25,
      defaultBreakMinutes: 5,
      liveTrackingActive: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("familyInvites").doc(INVITE_CODE).set({
      inviteCode: INVITE_CODE,
      familyId: FAMILY_ID,
      familyName: "Patel Family",
      ownerUid: ALICE_UID,
      createdAt: ts,
    })
  );
  return aliceDb;
}

test("Unauthenticated users are blocked from all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("families").doc(FAMILY_ID).get());
  await assertFails(unauthDb.collection("familyInvites").doc(INVITE_CODE).get());
  await assertFails(unauthDb.collection("families").where("memberUids", "array-contains", ALICE_UID).get());
});

test("User profile PII is strictly isolated to owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      preferredRole: "PARENT",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot read or write Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastTime(1000),
    })
  );

  // Alice can update activeFamilyId and preferredRole
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeFamilyId: FAMILY_ID,
      preferredRole: "STUDENT",
      updatedAt: pastTime(1000),
    })
  );
});

test("Family creation, invite code lookup, and member joining succeed while outsiders are denied", async () => {
  const aliceDb = await seedFamilyWithAlice();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  // Invite listing must be rejected; direct get succeeds for signed-in user
  await assertFails(bobDb.collection("familyInvites").get());
  await assertSucceeds(bobDb.collection("familyInvites").doc(INVITE_CODE).get());

  // Bob cannot read family before joining
  await assertFails(bobDb.collection("families").doc(FAMILY_ID).get());

  // Bob joins by adding only himself to memberUids
  await assertSucceeds(
    bobDb.collection("families").doc(FAMILY_ID).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: pastTime(1000),
    })
  );

  // Bob can now list families using memberUids filter; unfiltered list fails
  await assertSucceeds(
    bobDb.collection("families").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("families").get());

  // Charlie cannot read or hijack family
  await assertFails(charlieDb.collection("families").doc(FAMILY_ID).get());
  await assertFails(
    charlieDb.collection("families").doc(FAMILY_ID).update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      parentalControlEnabled: false,
      updatedAt: pastTime(500),
    })
  );

  // Alice can update school hours and location
  await assertSucceeds(
    aliceDb.collection("families").doc(FAMILY_ID).update({
      schoolStartMinutes: 510,
      schoolEndMinutes: 930,
      lastLocationLat: 37.7749,
      lastLocationLng: -122.4194,
      lastLocationAccuracy: 12.5,
      lastLocationLabel: "Oakridge High School",
      liveTrackingActive: true,
      locationUpdatedAt: pastTime(500),
      updatedAt: pastTime(500),
    })
  );
});

test("Study sessions enforce schema, terminal state locking, and memberUids filtering", async () => {
  const aliceDb = await seedFamilyWithAlice();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastTime();
  const sessionRef = aliceDb.collection("families").doc(FAMILY_ID).collection("studySessions").doc("sess_1");

  // Reject payload containing @DocumentId 'id' or ghost field
  await assertFails(
    aliceDb.collection("families").doc(FAMILY_ID).collection("studySessions").doc("sess_bad").set({
      id: "sess_bad",
      familyId: FAMILY_ID,
      userId: ALICE_UID,
      memberUids: [ALICE_UID],
      subject: "Mathematics",
      plannedMinutes: 25,
      completedMinutes: 0,
      breakMinutes: 5,
      status: "ACTIVE",
      distractionCount: 0,
      lockTriggered: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid create
  await assertSucceeds(
    sessionRef.set({
      familyId: FAMILY_ID,
      userId: ALICE_UID,
      memberUids: [ALICE_UID],
      subject: "Mathematics",
      plannedMinutes: 25,
      completedMinutes: 0,
      breakMinutes: 5,
      status: "ACTIVE",
      distractionCount: 0,
      lockTriggered: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query succeeds; unfiltered query fails
  await assertSucceeds(
    aliceDb.collection("families").doc(FAMILY_ID).collection("studySessions")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    aliceDb.collection("families").doc(FAMILY_ID).collection("studySessions").get()
  );

  // Complete session
  await assertSucceeds(
    sessionRef.update({
      completedMinutes: 25,
      status: "COMPLETED",
      distractionCount: 1,
      updatedAt: pastTime(1000),
    })
  );

  // Terminal state locking: cannot modify after COMPLETED
  await assertFails(
    sessionRef.update({
      distractionCount: 0,
      updatedAt: pastTime(500),
    })
  );

  // Outsider Charlie cannot read or write
  await assertFails(
    charlieDb.collection("families").doc(FAMILY_ID).collection("studySessions").doc("sess_1").get()
  );
});

test("Milestones, progress photos, lesson plans, and activity reports validate payloads and reject future timestamps", async () => {
  const aliceDb = await seedFamilyWithAlice();
  const ts = pastTime();
  const famRef = aliceDb.collection("families").doc(FAMILY_ID);

  // Milestone
  await assertSucceeds(
    famRef.collection("milestones").doc("mile_1").set({
      familyId: FAMILY_ID,
      userId: ALICE_UID,
      memberUids: [ALICE_UID],
      title: "Finish Algebra Worksheet",
      subject: "Mathematics",
      targetMinutes: 45,
      completedMinutes: 45,
      completed: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Progress photo (without optional localFilePath)
  await assertSucceeds(
    famRef.collection("progressPhotos").doc("photo_1").set({
      familyId: FAMILY_ID,
      userId: ALICE_UID,
      memberUids: [ALICE_UID],
      subject: "Mathematics",
      caption: "Solved equations 1-12",
      thumbnailBase64: "dGVzdF90aHVtYm5haWw=",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Lesson plan
  await assertSucceeds(
    famRef.collection("lessonPlans").doc("lesson_1").set({
      familyId: FAMILY_ID,
      userId: ALICE_UID,
      memberUids: [ALICE_UID],
      subject: "Science",
      title: "Photosynthesis Basics",
      summary: "Understand light reactions and chlorophyll.",
      steps: ["Read chapter 4", "Sketch chloroplast diagram", "Complete 5 review questions"],
      estimatedMinutes: 30,
      completed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Activity report
  await assertSucceeds(
    famRef.collection("activityReports").doc("rep_1").set({
      familyId: FAMILY_ID,
      userId: ALICE_UID,
      memberUids: [ALICE_UID],
      periodLabel: "Today's Summary",
      totalStudyMinutes: 75,
      sessionsCompleted: 3,
      distractionEvents: 1,
      milestoneRatePercent: 85,
      summaryText: "Strong morning focus across Mathematics and Science.",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp tampering
  await assertFails(
    famRef.collection("milestones").doc("mile_future").set({
      familyId: FAMILY_ID,
      userId: ALICE_UID,
      memberUids: [ALICE_UID],
      title: "Future Task",
      subject: "History",
      targetMinutes: 20,
      completedMinutes: 0,
      completed: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
