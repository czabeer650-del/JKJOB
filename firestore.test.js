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
const ADMIN_UID = "admin_uid_003";
const ADMIN_EMAIL = "czabeer650@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid_004", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function makeJobPayload(ownerId, status = "pending") {
  const now = new Date(Date.now() - 2000);
  return {
    ownerId,
    title: "Packing Executive",
    company: "Mumbai Logistics Hub",
    location: "Malad, Mumbai",
    phone: "919876543210",
    salary: "Rs 15,000 - 18,000/mo",
    jobType: "Packing / Warehouse",
    description: "Order packing, labeling, and dispatch coordination.",
    confirmedReal: true,
    status,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("jobs").where("status", "==", "verified").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("applications").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("jobs").doc("job_1").set(makeJobPayload(ALICE_UID)));
});

test("User profile PII isolation and partial update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@gmail.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Sharma",
      email: "alice@gmail.com",
      phone: "919876543210",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ fullName: "Hacked" }));

  // Valid owner partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "Alice S.",
      phone: "919123456789",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable email mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      email: "evil@gmail.com",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject extra ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Saved jobs subcollection is strictly owner-scoped", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedJobs").doc("job_101").set({
      userId: ALICE_UID,
      jobId: "job_101",
      savedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedJobs").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("savedJobs").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("savedJobs").doc("job_101").delete()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedJobs").doc("job_101").delete()
  );
});

test("Job submission, self-verify denial, spoofed admin denial, and real admin approval", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const spoofDb = spoofedAdminContext().firestore();
  const adminDb = adminContext().firestore();

  // Regular user cannot self-verify a job
  await assertFails(aliceDb.collection("jobs").doc("job_self").set(makeJobPayload(ALICE_UID, "verified")));

  // Regular user cannot include @DocumentId "id" key
  await assertFails(
    aliceDb.collection("jobs").doc("job_with_id").set({
      id: "job_with_id",
      ...makeJobPayload(ALICE_UID, "pending"),
    })
  );

  // Regular user submits valid pending job
  await assertSucceeds(aliceDb.collection("jobs").doc("job_pending_1").set(makeJobPayload(ALICE_UID, "pending")));

  // Other user cannot read someone else's pending job
  await assertFails(bobDb.collection("jobs").doc("job_pending_1").get());

  // Unverified spoofed admin email cannot approve
  await assertFails(
    spoofDb.collection("jobs").doc("job_pending_1").update({
      status: "verified",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner cannot approve their own job
  await assertFails(
    aliceDb.collection("jobs").doc("job_pending_1").update({
      status: "verified",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner CAN edit their pending job while keeping status pending
  await assertSucceeds(
    aliceDb.collection("jobs").doc("job_pending_1").update({
      title: "Senior Packing Executive",
      status: "pending",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Verified Admin CAN list pending queue and approve
  await assertSucceeds(adminDb.collection("jobs").where("status", "==", "pending").get());
  await assertSucceeds(
    adminDb.collection("jobs").doc("job_pending_1").update({
      status: "verified",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Once verified, any signed-in user can list verified jobs
  await assertSucceeds(bobDb.collection("jobs").where("status", "==", "verified").get());
  await assertSucceeds(bobDb.collection("jobs").doc("job_pending_1").get());

  // Unfiltered list fails for regular users
  await assertFails(bobDb.collection("jobs").get());

  // Tampered future timestamp fails
  const futurePayload = makeJobPayload(ALICE_UID, "pending");
  futurePayload.createdAt = new Date(Date.now() + 600000);
  futurePayload.updatedAt = new Date(Date.now() + 600000);
  await assertFails(aliceDb.collection("jobs").doc("job_future").set(futurePayload));
});

test("Applications require verified job and are isolated to applicant or admin", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(adminDb.collection("jobs").doc("job_v").set(makeJobPayload(ADMIN_UID, "verified")));
  await assertSucceeds(aliceDb.collection("jobs").doc("job_p").set(makeJobPayload(ALICE_UID, "pending")));

  // Cannot apply to pending job
  await assertFails(
    bobDb.collection("applications").doc("app_bad").set({
      userId: BOB_UID,
      jobId: "job_p",
      jobTitle: "Packing Executive",
      company: "Mumbai Logistics Hub",
      employerPhone: "919876543210",
      applicantName: "Bob Verma",
      applicantPhone: "919800000000",
      note: "Available immediately",
      createdAt: now,
    })
  );

  // Can apply to verified job
  await assertSucceeds(
    bobDb.collection("applications").doc("app_ok").set({
      userId: BOB_UID,
      jobId: "job_v",
      jobTitle: "Packing Executive",
      company: "Mumbai Logistics Hub",
      employerPhone: "919876543210",
      applicantName: "Bob Verma",
      applicantPhone: "919800000000",
      note: "2 years warehouse experience",
      createdAt: now,
    })
  );

  // Own query succeeds, unfiltered fails, cross-user read fails
  await assertSucceeds(bobDb.collection("applications").where("userId", "==", BOB_UID).get());
  await assertFails(bobDb.collection("applications").get());
  await assertFails(aliceDb.collection("applications").doc("app_ok").get());
  await assertSucceeds(adminDb.collection("applications").get());
});
