/**
 * OPTIONAL — only for projects on the Blaze (pay-as-you-go) plan.
 *
 * BGLITDesk works fully on the free Spark plan without this file: the app writes notification
 * documents itself and shows them (live while open, and a background check about every 15 minutes).
 * Deploying this function adds *instant* push notifications when the app is closed.
 *
 *   cd functions && npm install && cd .. && firebase deploy --only functions
 */
import { initializeApp } from "firebase-admin/app";
import { getFirestore, FieldValue, type QueryDocumentSnapshot } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { defineSecret } from "firebase-functions/params";
import * as nodemailer from "nodemailer";

initializeApp();

const REGION = "asia-south1"; // same as the Firestore database

export const pushNotification = onDocumentCreated(
  { document: "notifications/{id}", region: REGION },
  async (event) => {
    const n = event.data?.data();
    if (!n) return;
    const db = getFirestore();

    const recipients =
      n.audience === "ADMINS"
        ? (await db.collection("users").where("role", "==", "ADMIN").get()).docs
        : [await db.collection("users").doc(String(n.audience)).get()];

    const tokenOwners = new Map<string, string>();
    for (const doc of recipients) {
      const u = doc.data();
      if (!u || u.isActive === false || doc.id === n.createdBy) continue;
      if (n.audience === "ADMINS" && u.isApproved !== true) continue;
      for (const t of (u.fcmTokens ?? []) as string[]) tokenOwners.set(t, doc.id);
    }
    const tokens = [...tokenOwners.keys()];
    if (tokens.length === 0) return;

    // Data-only message: the app shows it and de-duplicates it with the in-app notification.
    const res = await getMessaging().sendEachForMulticast({
      tokens,
      data: {
        notificationId: event.params.id,
        title: String(n.title ?? "BGLITDesk"),
        body: String(n.body ?? ""),
        ticketId: n.ticketId ? String(n.ticketId) : "",
      },
      android: { priority: "high" },
    });

    // Remove tokens for uninstalled apps.
    const stale: Promise<unknown>[] = [];
    res.responses.forEach((r, i) => {
      const code = r.error?.code ?? "";
      if (code.includes("registration-token-not-registered") || code.includes("invalid-argument")) {
        const uid = tokenOwners.get(tokens[i])!;
        stale.push(db.collection("users").doc(uid).update({ fcmTokens: FieldValue.arrayRemove(tokens[i]) }));
      }
    });
    await Promise.all(stale);
  },
);

/**
 * Weekly troubleshoot report -> bgl.it@bitopibd.com (every Thursday 19:30 Asia/Dhaka).
 *
 * Needs the Blaze plan (scheduled functions) plus SMTP secrets:
 *   firebase functions:secrets:set SMTP_HOST
 *   firebase functions:secrets:set SMTP_PORT
 *   firebase functions:secrets:set SMTP_USER
 *   firebase functions:secrets:set SMTP_PASS
 *   firebase functions:secrets:set REPORT_FROM
 * then: firebase deploy --only functions
 */
const smtpHost = defineSecret("SMTP_HOST");
const smtpPort = defineSecret("SMTP_PORT");
const smtpUser = defineSecret("SMTP_USER");
const smtpPass = defineSecret("SMTP_PASS");
const reportFrom = defineSecret("REPORT_FROM");

const REPORT_TO = "bgl.it@bitopibd.com";

function csvCell(value: unknown): string {
  const text = String(value ?? "");
  return /[",\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
}

function dateText(value: unknown): string {
  const date = (value as { toDate?: () => Date } | null)?.toDate?.();
  return date ? date.toISOString() : "";
}

export const weeklyTroubleshootReport = onSchedule(
  {
    schedule: "30 19 * * 4",
    timeZone: "Asia/Dhaka",
    region: REGION,
    secrets: [smtpHost, smtpPort, smtpUser, smtpPass, reportFrom],
  },
  async () => {
    const db = getFirestore();
    const now = new Date();
    const weekAgo = new Date(now.getTime() - 7 * 24 * 60 * 60 * 1000);

    const snap = await db
      .collection("tickets")
      .where("createdAt", ">=", weekAgo)
      .orderBy("createdAt", "desc")
      .limit(1000)
      .get();

    const tickets: Array<Record<string, unknown>> = snap.docs.map((doc: QueryDocumentSnapshot) => ({ id: doc.id, ...doc.data() }));
    const byStatus = new Map<string, number>();
    const byPriority = new Map<string, number>();
    const byCategory = new Map<string, number>();
    for (const t of tickets) {
      const status = String(t.status ?? "UNKNOWN");
      const priority = String(t.priority ?? "UNKNOWN");
      const category = String(t.category ?? "Uncategorised");
      byStatus.set(status, (byStatus.get(status) ?? 0) + 1);
      byPriority.set(priority, (byPriority.get(priority) ?? 0) + 1);
      byCategory.set(category, (byCategory.get(category) ?? 0) + 1);
    }
    const resolved = tickets.filter((t) => ["RESOLVED", "CLOSED"].includes(String(t.status))).length;
    const open = tickets.length - resolved;

    const header = [
      "Ticket", "Title", "Category", "Sub-category", "Priority", "Status",
      "Requester", "Department", "Location", "Assignee", "Asset",
      "Created", "Resolved", "Root cause", "Action taken", "Parts used", "Rating",
    ];
    const rows = tickets.map((t) => {
      const resolution = (t.resolution ?? {}) as Record<string, unknown>;
      return [
        t.ticketNumber, t.title, t.category, t.subCategory, t.priority, t.status,
        t.requesterName, t.department, t.location, t.assigneeName ?? "",
        t.assetName || t.assetTag || "",
        dateText(t.createdAt), dateText(t.resolvedAt),
        resolution.rootCause ?? "", resolution.actionTaken ?? "", resolution.partsUsed ?? "",
        t.rating ?? "",
      ].map(csvCell).join(",");
    });
    const csv = [header.join(","), ...rows].join("\n");

    const summary = (title: string, map: Map<string, number>) =>
      `${title}: ${[...map.entries()].sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k} ${v}`).join(", ") || "none"}`;

    const text = [
      "BGL-IT Help — Weekly Troubleshoot Report",
      `Period: ${weekAgo.toISOString().slice(0, 10)} to ${now.toISOString().slice(0, 10)}`,
      "",
      `Total tickets: ${tickets.length}`,
      `Resolved/closed: ${resolved}`,
      `Still open: ${open}`,
      summary("By status", byStatus),
      summary("By priority", byPriority),
      summary("By category", byCategory),
      "",
      "Full troubleshoot details are attached as CSV.",
    ].join("\n");

    const transporter = nodemailer.createTransport({
      host: smtpHost.value(),
      port: Number(smtpPort.value() || 587),
      secure: Number(smtpPort.value() || 587) === 465,
      auth: { user: smtpUser.value(), pass: smtpPass.value() },
    });

    await transporter.sendMail({
      from: reportFrom.value(),
      to: REPORT_TO,
      subject: `BGL-IT Help Weekly Troubleshoot Report — ${now.toISOString().slice(0, 10)}`,
      text,
      attachments: [
        {
          filename: `bgl-weekly-troubleshoot-${now.toISOString().slice(0, 10)}.csv`,
          content: csv,
          contentType: "text/csv",
        },
      ],
    });
  },
);
