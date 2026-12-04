/**
 * @jest-environment node
 *
 * Email and password accounts kept in the browser (standalone builds).
 */
import { installBrowserStandIns, resetStorage } from "./testSetup";

installBrowserStandIns();

const { getLocalAuth, forgetAccount, hashPassword } = require("./localAuth");
const { accountForToken } = require("./localStore");

const { auth, fb } = getLocalAuth();
const PASSWORD = "Lift2026ok";

beforeEach(async () => {
  await fb.signOut();
  resetStorage();
});

test("TC-S30: sign-up stores a salted hash, never the password", async () => {
  const cred = await fb.createUserWithEmailAndPassword(auth, " New@Example.test ", PASSWORD);
  expect(fb.getAdditionalUserInfo(cred).isNewUser).toBe(true);
  expect(auth.currentUser.email).toBe("new@example.test");
  expect(auth.currentUser.emailVerified).toBe(true);

  const stored = JSON.stringify([localStorage.getItem("fittmm.local.accounts")]);
  expect(stored).not.toContain(PASSWORD);
  const account = Object.values(JSON.parse(localStorage.getItem("fittmm.local.accounts")))[0];
  expect(account.password.salt).toMatch(/^[0-9a-f]{32}$/);
  expect(account.password.hash).toMatch(/^[0-9a-f]{64}$/);
  expect(account.password.iterations).toBeGreaterThanOrEqual(600000);
  // Same password, different salt, different hash
  const again = await hashPassword(PASSWORD);
  expect(again.hash).not.toBe(account.password.hash);
});

test("TC-S31: sign-up rejects duplicates, bad emails and weak passwords", async () => {
  await fb.createUserWithEmailAndPassword(auth, "taken@example.test", PASSWORD);
  await expect(fb.createUserWithEmailAndPassword(auth, "TAKEN@example.test", PASSWORD)).rejects.toMatchObject({
    code: "auth/email-already-in-use",
  });
  await expect(fb.createUserWithEmailAndPassword(auth, "not-an-email", PASSWORD)).rejects.toMatchObject({
    code: "auth/invalid-email",
  });
  await expect(fb.createUserWithEmailAndPassword(auth, "weak@example.test", "password")).rejects.toMatchObject({
    code: "auth/weak-password",
  });
});

test("TC-S32: sign-in checks the password; sign-out revokes the token", async () => {
  await fb.createUserWithEmailAndPassword(auth, "login@example.test", PASSWORD);
  const firstToken = await auth.currentUser.getIdToken();
  await fb.signOut();
  expect(auth.currentUser).toBeNull();
  expect(accountForToken(firstToken)).toBeNull();

  await expect(fb.signInWithEmailAndPassword(auth, "login@example.test", "Wrong2026ok")).rejects.toMatchObject({
    code: "auth/invalid-credential",
  });
  await expect(fb.signInWithEmailAndPassword(auth, "nobody@example.test", PASSWORD)).rejects.toMatchObject({
    code: "auth/invalid-credential",
  });
  await fb.signInWithEmailAndPassword(auth, "LOGIN@example.test", PASSWORD);
  const token = await auth.currentUser.getIdToken();
  expect(token).not.toBe(firstToken);
  expect(accountForToken(token).email).toBe("login@example.test");
});

test("TC-S33: 'keep me signed in' off keeps the session out of localStorage", async () => {
  await fb.createUserWithEmailAndPassword(auth, "session@example.test", PASSWORD);
  await fb.signOut();
  await fb.setPersistence(auth, fb.browserSessionPersistence);
  await fb.signInWithEmailAndPassword(auth, "session@example.test", PASSWORD);
  expect(sessionStorage.getItem("fittmm.local.session")).not.toBeNull();
  expect(localStorage.getItem("fittmm.local.session")).toBeNull();
  await fb.setPersistence(auth, fb.browserLocalPersistence);
});

test("TC-S34: changing the password needs the current one", async () => {
  await fb.createUserWithEmailAndPassword(auth, "change@example.test", PASSWORD);
  const user = auth.currentUser;
  await expect(
    fb.reauthenticateWithCredential(user, fb.EmailAuthProvider.credential(user.email, "Wrong2026ok"))
  ).rejects.toMatchObject({ code: "auth/invalid-credential" });
  await fb.reauthenticateWithCredential(user, fb.EmailAuthProvider.credential(user.email, PASSWORD));
  await expect(fb.updatePassword(user, "short")).rejects.toMatchObject({ code: "auth/weak-password" });
  await fb.updatePassword(user, "Newer2026ok");
  await fb.signOut();
  await expect(fb.signInWithEmailAndPassword(auth, "change@example.test", PASSWORD)).rejects.toBeTruthy();
  await fb.signInWithEmailAndPassword(auth, "change@example.test", "Newer2026ok");
  expect(auth.currentUser.email).toBe("change@example.test");
});

test("TC-S35: deleting or forgetting an account removes it and its data", async () => {
  await fb.createUserWithEmailAndPassword(auth, "gone@example.test", PASSWORD);
  const account = Object.values(JSON.parse(localStorage.getItem("fittmm.local.accounts")))[0];
  localStorage.setItem(`fittmm.local.data.${account.id}`, "{}");
  await auth.currentUser.delete();
  expect(auth.currentUser).toBeNull();
  expect(localStorage.getItem(`fittmm.local.data.${account.id}`)).toBeNull();
  await expect(fb.signInWithEmailAndPassword(auth, "gone@example.test", PASSWORD)).rejects.toBeTruthy();

  await fb.createUserWithEmailAndPassword(auth, "forgot@example.test", PASSWORD);
  expect(forgetAccount("nobody@example.test")).toBe(false);
  expect(forgetAccount("FORGOT@example.test")).toBe(true);
  expect(auth.currentUser).toBeNull();
  await fb.createUserWithEmailAndPassword(auth, "forgot@example.test", PASSWORD);
});

test("TC-S36: server-only sign-in methods say they're unavailable", async () => {
  await expect(fb.signInWithPopup(auth, new fb.GoogleAuthProvider())).rejects.toMatchObject({
    code: "auth/operation-not-allowed",
  });
  await expect(fb.sendPasswordResetEmail(auth, "x@example.test")).rejects.toMatchObject({
    code: "auth/operation-not-allowed",
  });
});
