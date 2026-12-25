const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_001";
const BOB_UID = "bob_user_002";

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

const past = (ms = 5000) => new Date(Date.now() - ms);
const future = (ms = 60000) => new Date(Date.now() + ms);

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("knowledge").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").doc("t1").set({
      userId: ALICE_UID,
      title: "Hack",
      notes: "",
      completed: false,
      priority: "HIGH",
      createdAt: past(),
      updatedAt: past(),
    })
  );
});

test("User profile: owner create/update works, cross-user & ghost field denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredLanguage: "BILINGUAL",
      activeClient: "android",
      createdAt: past(),
      updatedAt: past(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "SW",
      updatedAt: past(1000),
    })
  );

  // Cross-user read & write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Bob", updatedAt: past(500) }));

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({ displayName: "Alice2", updatedAt: future() })
  );

  // Ghost field / role escalation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({ isAdmin: true, updatedAt: past(500) })
  );
});

test("Conversations & messages: owner full lifecycle and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");

  // Empty list allowed for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get());

  // Create without `@DocumentId` id field
  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "New Chat",
      moduleId: "personal_assistant",
      languageMode: "AUTO",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: past(8000),
      updatedAt: past(8000),
    })
  );

  // Extra `id` field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_bad").set({
      id: "conv_bad",
      userId: ALICE_UID,
      title: "Bad",
      moduleId: "personal_assistant",
      languageMode: "AUTO",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Rename action
  await assertSucceeds(
    convRef.update({
      title: "Plan ya Wiki",
      updatedAt: past(4000),
    })
  );

  // Record first message metadata + auto-title
  await assertSucceeds(
    convRef.update({
      title: "Habari za Asubuhi",
      lastMessagePreview: "Habari! Naweza kukusaidiaje leo?",
      messageCount: 2,
      updatedAt: past(2000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    convRef.update({
      createdAt: past(100),
      updatedAt: past(100),
    })
  );

  // Messages create (user & model), no updates allowed
  const msgRef = convRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "USER",
      content: "Habari yako?",
      createdAt: past(3000),
    })
  );

  await assertSucceeds(
    convRef.collection("messages").doc("msg_2").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "MODEL",
      content: "Nzuri sana! Karibu MR CYBER AI.",
      modelName: "gemini-4-hydrogen",
      languageHint: "SW",
      createdAt: past(2500),
    })
  );

  await assertFails(msgRef.update({ content: "Tampered" }));
  await assertSucceeds(convRef.collection("messages").get());

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").collection("messages").get());

  // Owner delete allowed
  await assertSucceeds(msgRef.delete());
  await assertSucceeds(convRef.delete());
});

test("Knowledge Library: CRUD, bounded tags, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("knowledge").doc("k_1");

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("knowledge").get());

  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      title: "OWASP Top 10 Quick Note",
      content: "Broken access control remains the leading web risk.",
      category: "CYBERSECURITY",
      language: "EN",
      tags: ["security", "owasp"],
      createdAt: past(5000),
      updatedAt: past(5000),
    })
  );

  await assertSucceeds(
    ref.update({
      title: "OWASP Top 10 Summary",
      tags: ["security", "owasp", "phase1"],
      updatedAt: past(1000),
    })
  );

  // Too many tags rejected
  await assertFails(
    ref.update({
      tags: ["a", "b", "c", "d", "e", "f", "g", "h", "i"],
      updatedAt: past(500),
    })
  );

  // Cross-user denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("knowledge").doc("k_1").get());

  await assertSucceeds(ref.delete());
});

test("Tasks: create, toggle completed, edit, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const taskRef = aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1");

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tasks").get());

  await assertSucceeds(
    taskRef.set({
      userId: ALICE_UID,
      title: "Review Forex module spec",
      notes: "Phase 2 data feed contract",
      completed: false,
      priority: "HIGH",
      createdAt: past(5000),
      updatedAt: past(5000),
    })
  );

  // Toggle completed action
  await assertSucceeds(
    taskRef.update({
      completed: true,
      updatedAt: past(2000),
    })
  );

  // Invalid priority rejected
  await assertFails(
    taskRef.update({
      priority: "URGENT",
      updatedAt: past(1000),
    })
  );

  // Cross-user denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
    completed: false,
    updatedAt: past(500),
  }));

  await assertSucceeds(taskRef.delete());
});
