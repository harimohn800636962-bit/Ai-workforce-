const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_workforce_1";
const BOB_UID = "bob_workforce_2";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function nowPast() {
  return new Date(Date.now() - 1000);
}

test("Unauthenticated users cannot read or write any AI Workforce collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/agents`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/approvals`).get());
});

test("Cross-user isolation blocks Bob from accessing Alice's agents and tasks", async () => {
  const ts = nowPast();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE_UID}/agents/agent_1`).set({
      userId: ALICE_UID, name: "Research Agent", role: "Researcher",
      description: "Researches topics", category: "Research",
      capabilities: ["Search"], tags: ["research"],
      systemInstructions: "You are a researcher.", providerId: "firebase_ai",
      modelName: "gemini-4-hydrogen", enabled: true,
      tools: ["web_search"], permissions: ["READ_MEMORY"],
      tasksCompleted: 0, tasksFailed: 0, avgLatencyMs: 0,
      createdAt: ts, updatedAt: ts,
    });
  });
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.doc(`users/${ALICE_UID}/agents/agent_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/agents`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/agents/agent_1`).update({ enabled: false, updatedAt: nowPast() }));
});

test("Owner can create, update, and list agents with strict schema enforcement", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();
  const validAgent = {
    userId: ALICE_UID, name: "Developer Agent", role: "Software Engineer",
    description: "Writes clean code", category: "Engineering",
    capabilities: ["Kotlin", "Compose"], tags: ["dev"],
    systemInstructions: "Architect cleanly.", providerId: "firebase_ai",
    modelName: "gemini-4-hydrogen", enabled: true,
    tools: ["code_gen"], permissions: ["READ_MEMORY", "WRITE_REPORT"],
    tasksCompleted: 0, tasksFailed: 0, avgLatencyMs: 0,
    createdAt: ts, updatedAt: ts,
  };
  await assertSucceeds(db.doc(`users/${ALICE_UID}/agents/dev_1`).set(validAgent));
  await assertSucceeds(db.collection(`users/${ALICE_UID}/agents`).get());
  await assertSucceeds(db.doc(`users/${ALICE_UID}/agents/dev_1`).update({
    enabled: false, tasksCompleted: 2, updatedAt: nowPast(),
  }));
  // Reject ghost field
  await assertFails(db.doc(`users/${ALICE_UID}/agents/dev_2`).set({
    ...validAgent, id: "dev_2",
  }));
  // Reject future timestamp
  await assertFails(db.doc(`users/${ALICE_UID}/agents/dev_3`).set({
    ...validAgent, createdAt: new Date(Date.now() + 60000),
  }));
});

test("Approvals enforce PENDING on create and lock terminal APPROVED/REJECTED state", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();
  const approval = {
    userId: ALICE_UID, projectId: "proj_1", taskId: "task_1",
    agentName: "Marketing Agent", actionTitle: "Publish launch post",
    actionDescription: "Publish campaign externally",
    riskLevel: "HIGH", riskDetails: "External public communication",
    status: "PENDING", decidedBy: "", decisionNote: "",
    createdAt: ts, updatedAt: ts,
  };
  // Reject pre-approved creation (agents cannot approve own actions)
  await assertFails(db.doc(`users/${ALICE_UID}/approvals/app_bad`).set({
    ...approval, status: "APPROVED",
  }));
  await assertSucceeds(db.doc(`users/${ALICE_UID}/approvals/app_1`).set(approval));
  await assertSucceeds(db.doc(`users/${ALICE_UID}/approvals/app_1`).update({
    status: "APPROVED", decidedBy: "owner@example.com", decisionNote: "Looks good", updatedAt: nowPast(),
  }));
  // Once APPROVED, cannot revert or modify
  await assertFails(db.doc(`users/${ALICE_UID}/approvals/app_1`).update({
    status: "REJECTED", decidedBy: "owner@example.com", decisionNote: "Changed mind", updatedAt: nowPast(),
  }));
});

test("Messages and events are append-only (no client updates)", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();
  await assertSucceeds(db.doc(`users/${ALICE_UID}/messages/msg_1`).set({
    userId: ALICE_UID, projectId: "proj_1", taskId: "task_1",
    sender: "Manager AI", receiver: "Research Agent",
    messageType: "TASK_REQUEST", inputContext: "Analyze market",
    responseContent: "", status: "SENT", createdAt: ts,
  }));
  await assertFails(db.doc(`users/${ALICE_UID}/messages/msg_1`).update({
    status: "ERROR",
  }));
  await assertSucceeds(db.doc(`users/${ALICE_UID}/events/ev_1`).set({
    userId: ALICE_UID, projectId: "proj_1", eventType: "TASK_CREATED",
    actor: "Manager AI", summary: "Planned task", severity: "INFO",
    tokensUsed: 120, createdAt: ts,
  }));
  await assertFails(db.doc(`users/${ALICE_UID}/events/ev_1`).update({
    summary: "Tampered",
  }));
});
