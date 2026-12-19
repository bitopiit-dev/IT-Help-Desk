import { integer, sqliteTable, text } from "drizzle-orm/sqlite-core";

export const tickets = sqliteTable("tickets", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  number: text("number").notNull(),
  title: text("title").notNull(),
  description: text("description").notNull().default(""),
  category: text("category").notNull(),
  subCategory: text("sub_category").notNull().default(""),
  priority: text("priority", { enum: ["LOW", "MEDIUM", "HIGH", "CRITICAL"] }).notNull().default("MEDIUM"),
  status: text("status", {
    enum: ["NEW", "ASSIGNED", "IN_PROGRESS", "ON_HOLD_USER", "ON_HOLD_PARTS", "RESOLVED", "CLOSED", "REOPENED"],
  }).notNull().default("NEW"),
  requesterName: text("requester_name").notNull(),
  department: text("department").notNull().default(""),
  contact: text("contact").notNull().default(""),
  assetTag: text("asset_tag").notNull().default(""),
  assignee: text("assignee").notNull().default(""),
  rating: integer("rating"),
  reopenCount: integer("reopen_count").notNull().default(0),
  createdAt: integer("created_at", { mode: "timestamp_ms" }).notNull().$defaultFn(() => new Date()),
  firstResponseAt: integer("first_response_at", { mode: "timestamp_ms" }),
  resolvedAt: integer("resolved_at", { mode: "timestamp_ms" }),
  slaRespondDueAt: integer("sla_respond_due_at", { mode: "timestamp_ms" }).notNull(),
  slaResolveDueAt: integer("sla_resolve_due_at", { mode: "timestamp_ms" }).notNull(),
});

export const comments = sqliteTable("comments", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  ticketId: integer("ticket_id").notNull(),
  author: text("author").notNull(),
  role: text("role", { enum: ["USER", "ADMIN"] }).notNull().default("USER"),
  body: text("body").notNull(),
  internal: integer("internal").notNull().default(0),
  createdAt: integer("created_at", { mode: "timestamp_ms" }).notNull().$defaultFn(() => new Date()),
});
