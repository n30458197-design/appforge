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

function validProjectPayload(uid, now) {
  return {
    userId: uid,
    name: "FitPulse",
    appIdea: "App de entrenamiento con rutinas y progreso diario",
    framework: "FLUTTER",
    packageId: "com.appforge.fitpulse",
    primaryColorHex: "#FF6B35",
    releaseStage: "GENERATED",
    screenNames: ["Inicio", "Rutinas", "Progreso"],
    features: ["Auth", "Tema Oscuro"],
    buildConfigSummary: "flutter build apk --release && flutter build ipa",
    storeListingTitle: "FitPulse - Entrena Hoy",
    storeListingShortDesc: "Rutinas diarias guiadas sin complicaciones.",
    storeListingFullDesc: "Gestiona tus entrenamientos y metas de salud.",
    privacyPolicyReady: false,
    iconsReady: false,
    signingKeyReady: false,
    releaseTested: false,
    createdAt: now,
    updatedAt: now,
  };
}

function validFilePayload(projectId, now) {
  return {
    projectId,
    filePath: "lib/main.dart",
    language: "dart",
    content: "import 'package:flutter/material.dart';\nvoid main() => runApp(const MyApp());",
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

test("Unauthenticated user cannot read or write projects or files", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(validProjectPayload(ALICE_UID, now))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("files").get()
  );
});

test("Owner can atomically batch-create project + file, query list, partial update, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const projectRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");
  const fileRef = projectRef.collection("files").doc("file_1");

  const batch = aliceDb.batch();
  batch.set(projectRef, validProjectPayload(ALICE_UID, created));
  batch.set(fileRef, validFilePayload("proj_1", created));
  await assertSucceeds(batch.commit());

  // Mirror Kotlin queries
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertSucceeds(projectRef.collection("files").get());

  // Mirror Kotlin store checklist partial update
  await assertSucceeds(
    projectRef.update({
      privacyPolicyReady: true,
      iconsReady: true,
      releaseStage: "READY_FOR_STORE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable field mutation (createdAt)
  await assertFails(
    projectRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / @DocumentId id field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2").set({
      ...validProjectPayload(ALICE_UID, created),
      id: "proj_2",
    })
  );

  // Reject invalid framework enum or invalid packageId
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_3").set({
      ...validProjectPayload(ALICE_UID, created),
      framework: "KOTLIN",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_4").set({
      ...validProjectPayload(ALICE_UID, created),
      packageId: "invalidpackage",
    })
  );

  await assertSucceeds(fileRef.delete());
  await assertSucceeds(projectRef.delete());
});

test("Cross-user isolation: Bob cannot read or modify Alice's projects or files", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const now = new Date(Date.now() - 5000);
    const projRef = ctx.firestore().collection("users").doc(ALICE_UID).collection("projects").doc("proj_alice");
    await projRef.set(validProjectPayload(ALICE_UID, now));
    await projRef.collection("files").doc("f1").set(validFilePayload("proj_alice", now));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_alice").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_alice").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_alice").collection("files").get()
  );
});

test("Orphaned file write without parent project fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("non_existent_proj")
      .collection("files")
      .doc("file_orphan")
      .set(validFilePayload("non_existent_proj", now))
  );
});

test("Owner can atomically batch-update project and replace files during AI edit", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const projectRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_edit");
  const oldFileRef = projectRef.collection("files").doc("old_file");

  const initBatch = aliceDb.batch();
  initBatch.set(projectRef, validProjectPayload(ALICE_UID, created));
  initBatch.set(oldFileRef, validFilePayload("proj_edit", created));
  await assertSucceeds(initBatch.commit());

  const updated = new Date(Date.now() - 1000);
  const newFileRef = projectRef.collection("files").doc("new_file");
  const editBatch = aliceDb.batch();
  editBatch.update(projectRef, {
    name: "FitPulse Pro",
    appIdea: "App de entrenamiento con buscador y filtros avanzados",
    framework: "FLUTTER",
    packageId: "com.appforge.fitpulse",
    primaryColorHex: "#38BDF8",
    releaseStage: "GENERATED",
    screenNames: ["Inicio", "Buscar", "Rutinas", "Perfil"],
    features: ["Auth", "Tema Oscuro", "Buscador"],
    buildConfigSummary: "flutter build apk --release",
    storeListingTitle: "FitPulse Pro",
    storeListingShortDesc: "Rutinas y buscador inteligente.",
    storeListingFullDesc: "Gestiona tus entrenamientos y metas de salud con filtros.",
    updatedAt: updated,
  });
  editBatch.delete(oldFileRef);
  editBatch.set(newFileRef, {
    projectId: "proj_edit",
    filePath: "lib/main.dart",
    language: "dart",
    content: "// updated app\nvoid main() {}",
    createdAt: updated,
    updatedAt: updated,
  });
  await assertSucceeds(editBatch.commit());
});

