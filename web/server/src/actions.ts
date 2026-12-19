// BGL-IT Help Web — web version of the BGL-IT Help Android app (v2.6.1).
// Categories, priorities, statuses, SLA targets and the BGL-YYMMDD-XXXX
// ticket-number format mirror the app's domain model.
import { defineAction, z, type ActionsModule, type Ctx } from "@hatch/space-sdk";
import { asc, desc, eq, like } from "drizzle-orm";
import * as schema from "./schema";

const priority = z.enum(["LOW", "MEDIUM", "HIGH", "CRITICAL"]);
const status = z.enum([
  "NEW", "ASSIGNED", "IN_PROGRESS", "ON_HOLD_USER", "ON_HOLD_PARTS", "RESOLVED", "CLOSED", "REOPENED",
]);

// SLA targets from the app (Settings.kt SlaSettings.DEFAULT).
const SLA: Record<z.infer<typeof priority>, { respond: number; resolve: number }> = {
  CRITICAL: { respond: 15, resolve: 4 * 60 },
  HIGH: { respond: 60, resolve: 8 * 60 },
  MEDIUM: { respond: 4 * 60, resolve: 24 * 60 },
  LOW: { respond: 8 * 60, resolve: 72 * 60 },
};

const ticketShape = z.object({
  id: z.number(),
  number: z.string(),
  title: z.string(),
  description: z.string(),
  category: z.string(),
  subCategory: z.string(),
  priority,
  status,
  requesterName: z.string(),
  department: z.string(),
  contact: z.string(),
  assetTag: z.string(),
  assignee: z.string(),
  rating: z.number().nullable(),
  reopenCount: z.number(),
  createdAt: z.string(),
  firstResponseAt: z.string().nullable(),
  resolvedAt: z.string().nullable(),
  slaRespondDueAt: z.string(),
  slaResolveDueAt: z.string(),
});

type TicketRow = typeof schema.tickets.$inferSelect;
const toTicket = (r: TicketRow): z.infer<typeof ticketShape> => ({
  id: r.id,
  number: r.number,
  title: r.title,
  description: r.description,
  category: r.category,
  subCategory: r.subCategory,
  priority: r.priority,
  status: r.status,
  requesterName: r.requesterName,
  department: r.department,
  contact: r.contact,
  assetTag: r.assetTag,
  assignee: r.assignee,
  rating: r.rating,
  reopenCount: r.reopenCount,
  createdAt: r.createdAt.toISOString(),
  firstResponseAt: r.firstResponseAt?.toISOString() ?? null,
  resolvedAt: r.resolvedAt?.toISOString() ?? null,
  slaRespondDueAt: r.slaRespondDueAt.toISOString(),
  slaResolveDueAt: r.slaResolveDueAt.toISOString(),
});

// Ticket numbers use Bangladesh time, like the app: BGL-YYMMDD-XXXX.
function dhakaDayKey(d: Date): string {
  const parts = new Intl.DateTimeFormat("en-GB", {
    timeZone: "Asia/Dhaka", year: "2-digit", month: "2-digit", day: "2-digit",
  }).formatToParts(d);
  const get = (t: string) => parts.find((p) => p.type === t)?.value ?? "00";
  return `${get("year")}${get("month")}${get("day")}`;
}

// Only the artifact owner (Arif, the IT admin) may run admin operations;
// staff with the shared link can raise tickets, chat and confirm fixes.
const isAdmin = (ctx: Ctx) => ctx.viewer?.isOwner === true;
function requireAdmin(ctx: Ctx) {
  if (!isAdmin(ctx)) throw new Error("Admin only — this action is restricted to the IT admin.");
}

export const Actions = {
  listTickets: defineAction({
    description: "Lists all help-desk tickets, newest first.",
    request: z.object({}),
    response: z.object({ tickets: z.array(ticketShape), isAdmin: z.boolean() }),
    async handler(ctx) {
      const rows = await ctx.db<typeof schema>().select().from(schema.tickets)
        .orderBy(desc(schema.tickets.id)).limit(500);
      const admin = isAdmin(ctx);
      return {
        // Contact details are for the IT admin's eyes only.
        tickets: rows.map((r) => ({ ...toTicket(r), contact: admin ? r.contact : "" })),
        isAdmin: admin,
      };
    },
  }),

  createTicket: defineAction({
    description: "Raises a new IT ticket with the next BGL-YYMMDD-XXXX number and SLA due times for its priority.",
    request: z.object({
      title: z.string().trim().min(1).max(200),
      description: z.string().trim().max(4000).default(""),
      category: z.string().trim().min(1).max(80),
      subCategory: z.string().trim().max(80).default(""),
      priority: priority.default("MEDIUM"),
      requesterName: z.string().trim().min(1).max(120),
      department: z.string().trim().max(120).default(""),
      contact: z.string().trim().max(120).default(""),
      assetTag: z.string().trim().max(80).default(""),
    }),
    response: z.object({ ticket: ticketShape }),
    async handler(ctx, args) {
      const db = ctx.db<typeof schema>();
      const now = new Date();
      const day = dhakaDayKey(now);
      const todays = await db.select({ id: schema.tickets.id }).from(schema.tickets)
        .where(like(schema.tickets.number, `BGL-${day}-%`));
      const number = `BGL-${day}-${String(todays.length + 1).padStart(4, "0")}`;
      const sla = SLA[args.priority];
      const [row] = await db.insert(schema.tickets).values({
        number,
        title: args.title,
        description: args.description,
        category: args.category,
        subCategory: args.subCategory,
        priority: args.priority,
        requesterName: args.requesterName,
        department: args.department,
        contact: args.contact,
        assetTag: args.assetTag,
        createdAt: now,
        slaRespondDueAt: new Date(now.getTime() + sla.respond * 60_000),
        slaResolveDueAt: new Date(now.getTime() + sla.resolve * 60_000),
      }).returning();
      if (!row) throw new Error("Ticket could not be created. Please try again.");
      ctx.invalidateQueries();
      return { ticket: toTicket(row) };
    },
  }),

  updateTicket: defineAction({
    description: "Admin update: change a ticket's status, assignee or priority; records first response and resolution times.",
    request: z.object({
      id: z.number().int().positive(),
      status: status.optional(),
      assignee: z.string().trim().max(120).optional(),
      priority: priority.optional(),
    }),
    response: z.object({ ticket: ticketShape }),
    async handler(ctx, args) {
      // Requesters may only reopen their ticket; everything else is admin work.
      const requesterReopen = args.status === "REOPENED" && args.assignee === undefined && args.priority === undefined;
      if (!requesterReopen) requireAdmin(ctx);
      const db = ctx.db<typeof schema>();
      const [existing] = await db.select().from(schema.tickets).where(eq(schema.tickets.id, args.id));
      if (!existing) throw new Error("Ticket not found.");
      const now = new Date();
      const patch: Partial<TicketRow> = {};
      if (args.assignee !== undefined) patch.assignee = args.assignee;
      if (args.priority !== undefined && args.priority !== existing.priority) {
        patch.priority = args.priority;
        const sla = SLA[args.priority];
        patch.slaRespondDueAt = new Date(existing.createdAt.getTime() + sla.respond * 60_000);
        patch.slaResolveDueAt = new Date(existing.createdAt.getTime() + sla.resolve * 60_000);
      }
      if (args.status !== undefined) {
        patch.status = args.status;
        if (!existing.firstResponseAt && args.status !== "NEW") patch.firstResponseAt = now;
        if (args.status === "RESOLVED" || args.status === "CLOSED") {
          if (!existing.resolvedAt) patch.resolvedAt = now;
        } else {
          patch.resolvedAt = null;
        }
        if (args.status === "REOPENED") patch.reopenCount = existing.reopenCount + 1;
      }
      const [row] = await db.update(schema.tickets).set(patch)
        .where(eq(schema.tickets.id, args.id)).returning();
      if (!row) throw new Error("Ticket could not be updated.");
      ctx.invalidateQueries();
      return { ticket: toTicket(row) };
    },
  }),

  rateTicket: defineAction({
    description: "Requester confirms the fix (closes the ticket) and optionally rates it 1-5 stars.",
    request: z.object({
      id: z.number().int().positive(),
      rating: z.number().int().min(1).max(5).optional(),
    }),
    response: z.object({ ticket: ticketShape }),
    async handler(ctx, args) {
      const db = ctx.db<typeof schema>();
      const [row] = await db.update(schema.tickets)
        .set({ status: "CLOSED", ...(args.rating ? { rating: args.rating } : {}) })
        .where(eq(schema.tickets.id, args.id)).returning();
      if (!row) throw new Error("Ticket not found.");
      ctx.invalidateQueries();
      return { ticket: toTicket(row) };
    },
  }),

  deleteTicket: defineAction({
    description: "Permanently deletes a ticket and its messages.",
    request: z.object({ id: z.number().int().positive() }),
    response: z.object({ ok: z.literal(true) }),
    async handler(ctx, args): Promise<{ ok: true }> {
      requireAdmin(ctx);
      const db = ctx.db<typeof schema>();
      await db.batch([
        db.delete(schema.comments).where(eq(schema.comments.ticketId, args.id)),
        db.delete(schema.tickets).where(eq(schema.tickets.id, args.id)),
      ]);
      ctx.invalidateQueries();
      return { ok: true };
    },
  }),

  listComments: defineAction({
    description: "Lists the message thread of one ticket, oldest first.",
    request: z.object({ ticketId: z.number().int().positive() }),
    response: z.object({
      comments: z.array(z.object({
        id: z.number(), author: z.string(), role: z.enum(["USER", "ADMIN"]),
        body: z.string(), internal: z.boolean(), createdAt: z.string(),
      })),
    }),
    async handler(ctx, args) {
      const rows = await ctx.db<typeof schema>().select().from(schema.comments)
        .where(eq(schema.comments.ticketId, args.ticketId))
        .orderBy(asc(schema.comments.id)).limit(500);
      const visible = isAdmin(ctx) ? rows : rows.filter((r) => r.internal === 0);
      return {
        comments: visible.map((r) => ({
          id: r.id, author: r.author, role: r.role, body: r.body,
          internal: r.internal === 1, createdAt: r.createdAt.toISOString(),
        })),
      };
    },
  }),

  addComment: defineAction({
    description: "Adds a message (or an admin internal note) to a ticket thread; an admin reply stamps the first response.",
    request: z.object({
      ticketId: z.number().int().positive(),
      author: z.string().trim().min(1).max(120),
      role: z.enum(["USER", "ADMIN"]),
      body: z.string().trim().min(1).max(4000),
      internal: z.boolean().default(false),
    }),
    response: z.object({ ok: z.literal(true) }),
    async handler(ctx, args): Promise<{ ok: true }> {
      if (args.role === "ADMIN" || args.internal) requireAdmin(ctx);
      const db = ctx.db<typeof schema>();
      await db.insert(schema.comments).values({
        ticketId: args.ticketId, author: args.author, role: args.role,
        body: args.body, internal: args.internal && args.role === "ADMIN" ? 1 : 0,
      });
      if (args.role === "ADMIN" && !args.internal) {
        const [t] = await db.select().from(schema.tickets).where(eq(schema.tickets.id, args.ticketId));
        if (t && !t.firstResponseAt) {
          await db.update(schema.tickets).set({ firstResponseAt: new Date() })
            .where(eq(schema.tickets.id, args.ticketId));
        }
      }
      ctx.invalidateQueries();
      return { ok: true };
    },
  }),
} satisfies ActionsModule;
