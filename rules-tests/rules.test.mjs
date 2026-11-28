// Security rules tests for BGLITDesk. Run from this folder:  npm install && npm test
// (needs the Firebase CLI and Java for the Firestore emulator).
import { test, before, after, beforeEach } from "node:test";
import { readFileSync } from "node:fs";
import { initializeTestEnvironment, assertFails, assertSucceeds } from "@firebase/rules-unit-testing";
import {
  doc, getDoc, setDoc, updateDoc, collection, getDocs, query, where, serverTimestamp, arrayUnion, writeBatch,
} from "firebase/firestore";

let env;

const users = {
  emp: { name: "Rahim", email: "rahim@gmail.com", role: "USER", isApproved: true, isActive: true },
  other: { name: "Sumi", email: "sumi@yahoo.com", role: "USER", isApproved: true, isActive: true },
  pending: { name: "New", email: "new@outlook.com", role: "USER", isApproved: false, isActive: true },
  admin: { name: "Nadia", email: "nadia@bitopibd.com", role: "ADMIN", isApproved: true, isActive: true },
  admin2: { name: "Karim", email: "karim@bitopibd.com", role: "ADMIN", isApproved: true, isActive: true },
  boss: { name: "Boss", email: "boss@bitopibd.com", role: "SUPER_ADMIN", isApproved: true, isActive: true },
};

const DAY = 24 * 60 * 60 * 1000;

const ticket = (overrides = {}) => ({
  ticketNumber: "", title: "Printer jam", description: "Tray 2", category: "Printer", priority: "MEDIUM",
  status: "NEW", requesterId: "emp", requesterName: "Rahim", assigneeId: null, assigneeName: null,
  attachments: [], createdAt: serverTimestamp(), ...overrides,
});

const as = (uid) => env.authenticatedContext(uid, { email: users[uid]?.email ?? `${uid}@example.com` }).firestore();

const asset = (overrides = {}) => ({
  tag: "BGL-PC-00125", name: "Accounts PC 12", type: "Desktop", department: "Accounts",
  location: "SFB 7", assignedUserName: "", serialNumber: "", warrantyUntil: null,
  status: "ACTIVE", notes: "", createdBy: "admin", updatedBy: "admin", ...overrides,
});

const notification = (overrides = {}) => ({
  audience: "ADMINS", title: "t", body: "b", ticketId: null, kind: "TICKET", createdBy: "emp",
  createdAt: serverTimestamp(), readBy: [], ...overrides,
});

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-bglitdesk",
    firestore: { rules: readFileSync("../firestore.rules", "utf8") },
  });
});
after(async () => env.cleanup());

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    for (const [uid, u] of Object.entries(users)) await setDoc(doc(db, "users", uid), u);
    await setDoc(doc(db, "tickets", "t1"), { ...ticket(), createdAt: new Date() });
    // Fixed 2 days ago (can be reopened) and fixed 10 days ago (too late to reopen).
    await setDoc(doc(db, "tickets", "fixed"), {
      ...ticket({ status: "RESOLVED", assigneeId: "admin", assigneeName: "Nadia" }),
      createdAt: new Date(Date.now() - 3 * DAY), resolvedAt: new Date(Date.now() - 2 * DAY), onHoldTotalMs: 0,
    });
    await setDoc(doc(db, "tickets", "old"), {
      ...ticket({ status: "RESOLVED", assigneeId: "admin" }),
      createdAt: new Date(Date.now() - 11 * DAY), resolvedAt: new Date(Date.now() - 10 * DAY),
    });
    await setDoc(doc(db, "tickets", "t1", "comments", "c1"), { authorId: "admin", text: "public", isInternal: false });
    await setDoc(doc(db, "tickets", "t1", "comments", "c2"), { authorId: "admin", text: "secret", isInternal: true });
    await setDoc(doc(db, "notifications", "n1"), { ...notification({ audience: "emp", createdBy: "admin" }), createdAt: new Date() });
    await setDoc(doc(db, "assets", "BGL-PC-00125"), asset());
  });
});

test("anyone can sign up with any email, but only as an unapproved USER", async () => {
  const gmail = env.authenticatedContext("g", { email: "someone@gmail.com" }).firestore();
  await assertFails(setDoc(doc(gmail, "users", "g"), { name: "G", email: "someone@gmail.com", role: "ADMIN", isApproved: false, isActive: true }));
  await assertFails(setDoc(doc(gmail, "users", "g"), { name: "G", email: "someone@gmail.com", role: "USER", isApproved: true, isActive: true }));
  await assertFails(setDoc(doc(gmail, "users", "g"), { name: "G", email: "fake@bitopibd.com", role: "USER", isApproved: false, isActive: true }));
  await assertSucceeds(setDoc(doc(gmail, "users", "g"), { name: "G", email: "someone@gmail.com", role: "USER", isApproved: false, isActive: true }));
});

test("a new user can tell admins about their sign-up, nothing else", async () => {
  await assertSucceeds(setDoc(doc(as("pending"), "notifications", "s1"), notification({ kind: "SIGNUP", createdBy: "pending" })));
  await assertFails(setDoc(doc(as("pending"), "notifications", "s2"), notification({ kind: "TICKET", createdBy: "pending" })));
});

test("only admins approve people or change roles", async () => {
  await assertFails(updateDoc(doc(as("pending"), "users", "pending"), { isApproved: true }));
  await assertFails(updateDoc(doc(as("emp"), "users", "emp"), { role: "ADMIN" }));
  await assertSucceeds(updateDoc(doc(as("emp"), "users", "emp"), { phone: "01700000000" }));
  await assertSucceeds(updateDoc(doc(as("admin"), "users", "pending"), { isApproved: true }));
  await assertSucceeds(updateDoc(doc(as("admin"), "users", "emp"), { role: "ADMIN" }));
  await assertFails(updateDoc(doc(as("admin"), "users", "admin"), { role: "USER" }));
});

test("users cannot list other users; admins can", async () => {
  await assertFails(getDocs(collection(as("emp"), "users")));
  await assertSucceeds(getDocs(collection(as("admin"), "users")));
});

test("pending users cannot create tickets; approved users can, with a number from the counter", async () => {
  await assertFails(setDoc(doc(as("pending"), "tickets", "p1"), ticket({ requesterId: "pending" })));
  await assertSucceeds(setDoc(doc(as("emp"), "tickets", "t2"), ticket()));
  await assertSucceeds(setDoc(doc(as("emp"), "tickets", "t3"), ticket({ ticketNumber: "BGL-261022-0001" })));
  await assertSucceeds(setDoc(doc(as("emp"), "tickets", "t3old"), ticket({ ticketNumber: "BGL-2026-0001" })));
  await assertFails(setDoc(doc(as("emp"), "tickets", "t3bad"), ticket({ ticketNumber: "BGL-26102-0001" })));
  await assertFails(setDoc(doc(as("emp"), "tickets", "t4"), ticket({ ticketNumber: "HACK" })));
  await assertFails(setDoc(doc(as("emp"), "tickets", "t5"), ticket({ assigneeId: "admin" })));
});

test("counter can only go up by one", async () => {
  await assertSucceeds(setDoc(doc(as("emp"), "counters", "tickets-261022"), { value: 1 }));
  await assertFails(setDoc(doc(as("emp"), "counters", "tickets-261022"), { value: 5 }));
  await assertSucceeds(setDoc(doc(as("emp"), "counters", "tickets-261022"), { value: 2 }));
  await assertFails(setDoc(doc(as("emp"), "counters", "tickets-abc"), { value: 1 }));
});

test("users see only their own tickets", async () => {
  await assertSucceeds(getDoc(doc(as("emp"), "tickets", "t1")));
  await assertFails(getDoc(doc(as("other"), "tickets", "t1")));
  await assertSucceeds(getDoc(doc(as("admin"), "tickets", "t1")));
});

test("requester may cancel a new ticket but not resolve it; admins can", async () => {
  await assertFails(updateDoc(doc(as("emp"), "tickets", "t1"), { status: "RESOLVED" }));
  await assertSucceeds(updateDoc(doc(as("admin"), "tickets", "t1"), { status: "ASSIGNED", assigneeId: "admin2" }));
  await assertSucceeds(updateDoc(doc(as("emp"), "tickets", "t1"), { status: "CANCELLED" }));
});

test("internal notes are hidden from the requester", async () => {
  const db = as("emp");
  await assertSucceeds(getDocs(query(collection(db, "tickets", "t1", "comments"), where("isInternal", "==", false))));
  await assertFails(getDocs(collection(db, "tickets", "t1", "comments")));
  await assertFails(setDoc(doc(db, "tickets", "t1", "comments", "x"), { authorId: "emp", text: "hi", isInternal: true }));
});

test("photos: uploader and requester can read, strangers cannot", async () => {
  await assertSucceeds(setDoc(doc(as("admin"), "tickets", "t1", "images", "i1"), { data: "abc", createdBy: "admin" }));
  await assertSucceeds(getDoc(doc(as("emp"), "tickets", "t1", "images", "i1")));
  await assertFails(getDoc(doc(as("other"), "tickets", "t1", "images", "i1")));
});

test("notifications: own feed only, and you can only mark yourself as read", async () => {
  await assertSucceeds(getDocs(query(collection(as("emp"), "notifications"), where("audience", "in", ["emp"]))));
  await assertFails(getDocs(query(collection(as("other"), "notifications"), where("audience", "in", ["emp"]))));
  await assertSucceeds(getDocs(query(collection(as("admin"), "notifications"), where("audience", "in", ["admin", "ADMINS"]))));
  await assertSucceeds(updateDoc(doc(as("emp"), "notifications", "n1"), { readBy: arrayUnion("emp") }));
  await assertFails(updateDoc(doc(as("emp"), "notifications", "n1"), { readBy: arrayUnion("someoneElse") }));
});

test("only a Super Admin can grant Super Admin or change User Priority", async () => {
  await assertFails(updateDoc(doc(as("admin"), "users", "emp"), { role: "SUPER_ADMIN" }));
  await assertFails(updateDoc(doc(as("admin"), "users", "emp"), { role: "OWNER" }));
  await assertSucceeds(updateDoc(doc(as("boss"), "users", "emp"), { role: "SUPER_ADMIN" }));
  await assertFails(updateDoc(doc(as("admin"), "users", "other"), { userPriority: "VIP" }));
  await assertSucceeds(updateDoc(doc(as("boss"), "users", "other"), { userPriority: "VIP" }));
});

test("users cannot set their own priority or admin-managed fields", async () => {
  await assertFails(updateDoc(doc(as("emp"), "users", "emp"), { userPriority: "VIP" }));
  await assertFails(updateDoc(doc(as("emp"), "users", "emp"), { extraFields: { Designation: "CEO" } }));
  await assertSucceeds(updateDoc(doc(as("emp"), "users", "emp"), { name: "Rahim Uddin", location: "3rd floor" }));
});

test("requester cannot rewrite SLA timing fields", async () => {
  const db = as("emp");
  await assertFails(updateDoc(doc(db, "tickets", "fixed"), { onHoldTotalMs: 999999999 }));
  await assertFails(updateDoc(doc(db, "tickets", "fixed"), { resolvedAt: new Date() }));
  await assertFails(updateDoc(doc(db, "tickets", "fixed"), { status: "CLOSED", closedAt: new Date(0) }));
  await assertSucceeds(updateDoc(doc(db, "tickets", "fixed"), { status: "CLOSED", closedAt: serverTimestamp() }));
});

test("requester can rate only a fixed ticket", async () => {
  await assertFails(updateDoc(doc(as("emp"), "tickets", "t1"), { rating: 5, ratedAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(doc(as("emp"), "tickets", "fixed"), { rating: 5, ratingComment: "Thanks", ratedAt: serverTimestamp() }));
});

test("requester can reopen within 7 days of the fix, not after", async () => {
  const reopen = { status: "REOPENED", resolvedAt: null, closedAt: null, reopenedAt: serverTimestamp(), reopenCount: 1 };
  await assertSucceeds(updateDoc(doc(as("emp"), "tickets", "fixed"), reopen));
  await assertFails(updateDoc(doc(as("emp"), "tickets", "old"), reopen));
  await assertSucceeds(updateDoc(doc(as("admin"), "tickets", "old"), reopen));
});

test("users can notify the admins or their own ticket's assignee, nobody else", async () => {
  const db = as("emp");
  await assertSucceeds(setDoc(doc(db, "notifications", "u1"), notification()));
  await assertSucceeds(setDoc(doc(db, "notifications", "u2"), notification({ audience: "admin", ticketId: "fixed" })));
  await assertFails(setDoc(doc(db, "notifications", "u3"), notification({ audience: "other", ticketId: "fixed" })));
  await assertFails(setDoc(doc(db, "notifications", "u4"), notification({ audience: "other" })));
  await assertSucceeds(setDoc(doc(as("admin"), "notifications", "a1"), notification({ audience: "other", createdBy: "admin" })));
});

test("a ticket saved offline gets its number later, once, and only from the counter", async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, "tickets", "offline"), { ...ticket(), createdAt: new Date() });
    await setDoc(doc(db, "tickets", "numbered"), { ...ticket({ ticketNumber: "BGL-261022-0001" }), createdAt: new Date() });
    await setDoc(doc(db, "counters", "tickets-261022"), { value: 3 });
  });
  const numberIt = (uid, ticketId, counterValue, number) => {
    const db = as(uid);
    const b = writeBatch(db);
    b.set(doc(db, "counters", "tickets-261022"), { value: counterValue });
    b.update(doc(db, "tickets", ticketId), { ticketNumber: number });
    return b.commit();
  };
  // A made-up number, without moving the counter.
  await assertFails(updateDoc(doc(as("emp"), "tickets", "offline"), { ticketNumber: "BGL-261022-0099" }));
  // Counter moves to 4 but the ticket claims 7.
  await assertFails(numberIt("emp", "offline", 4, "BGL-261022-0007"));
  // Someone else's ticket.
  await assertFails(numberIt("other", "offline", 4, "BGL-261022-0004"));
  // A ticket that already has a number keeps it.
  await assertFails(numberIt("emp", "numbered", 4, "BGL-261022-0004"));
  // The requester's phone numbers it correctly.
  await assertSucceeds(numberIt("emp", "offline", 4, "BGL-261022-0004"));
  // And it cannot be renumbered afterwards, not even by an admin.
  await assertFails(numberIt("admin", "offline", 5, "BGL-261022-0005"));
});

test("an admin's phone can number a requester's offline ticket", async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), "tickets", "offline2"), { ...ticket(), createdAt: new Date() });
  });
  const db = as("admin");
  const b = writeBatch(db);
  b.set(doc(db, "counters", "tickets-261023"), { value: 1 });
  b.update(doc(db, "tickets", "offline2"), { ticketNumber: "BGL-261023-0001" });
  await assertSucceeds(b.commit());
});

test("assets: active users can read, only admins can write valid assets", async () => {
  await assertSucceeds(getDoc(doc(as("emp"), "assets", "BGL-PC-00125")));
  await assertFails(getDoc(doc(as("pending"), "assets", "BGL-PC-00125")));
  await assertFails(setDoc(doc(as("emp"), "assets", "BGL-PC-00999"), asset({ tag: "BGL-PC-00999" })));
  await assertSucceeds(setDoc(doc(as("admin"), "assets", "BGL-PC-00999"), asset({ tag: "BGL-PC-00999" })));
  await assertFails(setDoc(doc(as("admin"), "assets", "BGL-PC-00888"), asset({ tag: "BGL-PC-00888", status: "BROKEN" })));
  await assertFails(setDoc(doc(as("admin"), "assets", "BGL-PC-00777"), asset({ tag: "OTHER" })));
});

test("tickets can carry asset links, with bounded asset fields", async () => {
  await assertSucceeds(setDoc(doc(as("emp"), "tickets", "asset1"), ticket({
    assetTag: "BGL-PC-00125", assetId: "BGL-PC-00125", assetName: "Accounts PC 12", assetType: "Desktop",
  })));
  await assertFails(setDoc(doc(as("emp"), "tickets", "asset2"), ticket({ assetName: "x".repeat(81) })));
});
