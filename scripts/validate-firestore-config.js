#!/usr/bin/env node
"use strict";

const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const root = path.resolve(__dirname, "..");
const read = (file) => fs.readFileSync(path.join(root, file), "utf8");
const readJson = (file) => JSON.parse(read(file));
const resource = (xml, name) => {
  const match = xml.match(new RegExp('<string\\s+name="' + name + '"[^>]*>([^<]+)<\\/string>'));
  assert.ok(match, "Missing Android string resource: " + name);
  return match[1].trim();
};

const expectedProject = "kapi-kluska";
const expectedBucket = "kapi-kluska.firebasestorage.app";
const expectedDatabase = "ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8";
const expectedPackage = "com.aistudio.kapikluska.kf5f";
const expectedAppId = "1:779943838263:android:2e1f7946052cc93fc8f5b2";

const firebaseRc = readJson(".firebaserc");
const appFirebaseRc = readJson("app/.firebaserc");
assert.equal(firebaseRc.projects.default, expectedProject, "Root Firebase alias points at the wrong project");
assert.equal(appFirebaseRc.projects.default, expectedProject, "App Firebase alias points at the wrong project");

const deployConfig = readJson("firebase.json");
assert.ok(Array.isArray(deployConfig.firestore), "Root firebase.json must declare Firestore targets as an array");
assert.equal(deployConfig.firestore.length, 1, "Exactly one production Firestore target is allowed");
assert.equal(deployConfig.firestore[0].database, expectedDatabase, "Root deploy target points at the wrong Firestore database");
assert.equal(deployConfig.firestore[0].rules, "firestore.rules", "Root deploy target must use root firestore.rules");

const appHostingConfig = readJson("app/firebase.json");
assert.ok(!Object.prototype.hasOwnProperty.call(appHostingConfig, "firestore"),
  "The app hosting config must not become a second/ambiguous Firestore rules deployment target");

const androidResources = read("app/src/main/res/values/firebase_applet_config.xml");
assert.equal(resource(androidResources, "firebase_project_id"), expectedProject);
assert.equal(resource(androidResources, "firebase_storage_bucket"), expectedBucket);
assert.equal(resource(androidResources, "firestore_database_id"), expectedDatabase);

const webConfig = readJson("firebase-applet-config.json");
assert.equal(webConfig.projectId, expectedProject);
assert.equal(webConfig.storageBucket, expectedBucket);

const googleServices = readJson("config/firebase-android-google-services.json");
assert.equal(googleServices.project_info.project_id, expectedProject);
assert.equal(googleServices.project_info.storage_bucket, expectedBucket);
const matchingClients = googleServices.client.filter((client) =>
  client.client_info.android_client_info.package_name === expectedPackage);
assert.equal(matchingClients.length, 1, "Expected exactly one registered Firebase client for the production Android package");
assert.equal(matchingClients[0].client_info.mobilesdk_app_id, expectedAppId);

const rootRules = read("firestore.rules");
const appRules = read("app/firestore.rules");
assert.equal(appRules, rootRules, "Root and app Firestore rules copies have drifted");

for (const file of ["app/src/main/assets/admin_panel.html", "app/build_glass_wms.js"]) {
  const content = read(file);
  assert.ok(!content.includes("round-tracker-6q6d2"),
    file + " still contains the retired Firebase project id");
  assert.ok(!content.includes("firebase.initializeApp(firebaseConfig)"),
    file + " must not initialize a JS Firestore client to a second/default database");
  assert.ok(content.includes("Firebase JS fallback is intentionally disabled"),
    file + " must explain why it does not fall back to another Firestore database");
  assert.ok(content.includes("Never invent warehouse records"),
    file + " must not display fabricated sample warehouse records in offline mode");
  assert.ok(!content.includes('id: "JJD0000302910192801"'),
    file + " still seeds the old fabricated DHL sample record (a textbox placeholder is allowed)");
}

const standalonePanel = read("app/KapiKluska_Web_Admin_Standalone.html");
assert.ok(standalonePanel.includes(expectedDatabase),
  "Standalone web panel must connect to the canonical named Firestore database " + expectedDatabase);
assert.ok(standalonePanel.includes("GoogleAuthProvider"),
  "Standalone web panel must authenticate with Firebase Google Sign-In");
assert.ok(!standalonePanel.includes("kapi-kluska/(default)"),
  "Standalone web panel must no longer point to the legacy (default) database");
assert.ok(!standalonePanel.includes("Firebase (oddzielna baza)"),
  "Standalone web panel must not label the database as separate");
assert.ok(!standalonePanel.includes('id: "JJD0000302910192801"'),
  "Standalone web panel must not seed fabricated sample package records");

console.log("PASS: one canonical Android Firebase project, Storage bucket and named Firestore database.");
console.log("PASS: root/app Firestore rules are identical and the deploy target is unambiguous.");
console.log("PASS: embedded Android panel cannot silently connect to a legacy/default Firestore database.");
console.log("PASS: standalone web admin panel is unified onto the exact canonical named Firestore database with Google Sign-In.");
