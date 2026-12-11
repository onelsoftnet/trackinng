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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("circles").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("circle_invites").doc("KIN999").get());
});

test("User profile isolation and strict schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      sharingEnabled: true,
      drivingDetectionEnabled: false,
      crashDetectionEnabled: false,
      shareBatteryAndNetwork: true,
      historyRetentionHours: 168,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read & write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));

  // Ghost field & future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice 2",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      sharingEnabled: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Circle creation, invite lookup, joining with valid code, and subcollection isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("circles").doc("circle_1").set({
      name: "Miller Family",
      description: "Daily safety circle",
      ownerId: ALICE_UID,
      inviteCode: "MILLER77",
      lastJoinCode: "",
      memberUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("circle_invites").doc("MILLER77").set({
      circleId: "circle_1",
      circleName: "Miller Family",
      createdBy: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Invite list query is strictly denied
  await assertFails(bobDb.collection("circle_invites").get());

  // Unfiltered circles list is denied; filtered query succeeds for member
  await assertFails(aliceDb.collection("circles").get());
  await assertSucceeds(aliceDb.collection("circles").where("memberUids", "array-contains", ALICE_UID).get());

  // Non-member Bob cannot read circle directly before joining, nor join with wrong code
  await assertFails(bobDb.collection("circles").doc("circle_1").get());
  await assertFails(
    bobDb.collection("circles").doc("circle_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      lastJoinCode: "WRONGCODE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob looks up invite code and joins circle_1
  await assertSucceeds(bobDb.collection("circle_invites").doc("MILLER77").get());
  await assertSucceeds(
    bobDb.collection("circles").doc("circle_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      lastJoinCode: "MILLER77",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob creates his own member telemetry doc
  await assertSucceeds(
    bobDb.collection("circles").doc("circle_1").collection("members").doc(BOB_UID).set({
      userId: BOB_UID,
      circleId: "circle_1",
      memberUids: [ALICE_UID, BOB_UID],
      displayName: "Bob",
      role: "MEMBER",
      sharingPaused: false,
      locationPermissionMode: "LIVE",
      latitude: 37.7749,
      longitude: -122.4194,
      accuracyMeters: 12.0,
      speedMps: 0.0,
      bearingDeg: 0.0,
      batteryPercent: 88,
      networkType: "WIFI",
      drivingStatus: "STATIONARY",
      sosActive: false,
      tempShareExpiresAtMs: 0,
      lastLocationUpdatedAt: new Date(Date.now() - 1000),
      createdAt: ts,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Charlie (outsider) cannot read members or places or messages
  await assertFails(
    charlieDb.collection("circles").doc("circle_1").collection("members")
      .where("memberUids", "array-contains", CHARLIE_UID).get()
  );
  await assertFails(charlieDb.collection("circles").doc("circle_1").collection("members").doc(BOB_UID).get());
});

test("Places, Trips (immutable after COMPLETED), Messages, and Alerts rules parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await aliceDb.collection("circles").doc("c1").set({
    name: "Home",
    ownerId: ALICE_UID,
    inviteCode: "HOME1234",
    memberUids: [ALICE_UID],
    createdAt: ts,
    updatedAt: ts,
  });

  await assertSucceeds(
    aliceDb.collection("circles").doc("c1").collection("places").doc("p1").set({
      circleId: "c1",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Home Base",
      category: "HOME",
      address: "123 Maple St",
      latitude: 37.78,
      longitude: -122.41,
      radiusMeters: 200,
      notifyArrival: true,
      notifyDeparture: true,
      alertRecipientUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Trip creation and completion lock
  await assertSucceeds(
    aliceDb.collection("circles").doc("c1").collection("trips").doc("t1").set({
      circleId: "c1",
      userId: ALICE_UID,
      driverName: "Alice",
      memberUids: [ALICE_UID],
      status: "ACTIVE",
      startLabel: "Home",
      endLabel: "In Transit",
      startLat: 37.78,
      startLng: -122.41,
      endLat: 37.78,
      endLng: -122.41,
      routePointsEncoded: "37.78,-122.41",
      distanceMeters: 0.0,
      durationSeconds: 0,
      avgSpeedKmh: 0.0,
      maxSpeedKmh: 0.0,
      etaMinutes: 15,
      startedAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("circles").doc("c1").collection("trips").doc("t1").update({
      status: "COMPLETED",
      distanceMeters: 4200.5,
      durationSeconds: 480,
      avgSpeedKmh: 31.5,
      maxSpeedKmh: 58.0,
      etaMinutes: 0,
      endedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Once COMPLETED, driver cannot tamper with trip distance
  await assertFails(
    aliceDb.collection("circles").doc("c1").collection("trips").doc("t1").update({
      distanceMeters: 100.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Circle message and SOS alert
  await assertSucceeds(
    aliceDb.collection("circles").doc("c1").collection("messages").doc("m1").set({
      circleId: "c1",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID],
      text: "Heading home now",
      messageType: "LOCATION_PIN",
      sharedLat: 37.78,
      sharedLng: -122.41,
      sharedPlaceName: "Market St",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("circles").doc("c1").collection("alerts").doc("a1").set({
      circleId: "c1",
      actorId: ALICE_UID,
      actorName: "Alice",
      memberUids: [ALICE_UID],
      alertType: "SOS",
      title: "SOS Emergency Alert",
      message: "Alice triggered an SOS alert.",
      latitude: 37.78,
      longitude: -122.41,
      resolved: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
