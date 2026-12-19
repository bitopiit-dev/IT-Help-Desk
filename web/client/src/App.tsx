import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { SafeAreaTopScrim } from "@hatch/space-sdk/client";
import { actionFields } from "@hatch/space-sdk/fields" with { type: "macro" };
import type { Actions } from "../../server/src/actions";
import { api, type ApiResponse } from "./api";

const FIELDS = actionFields<typeof Actions>();

type Ticket = ApiResponse<typeof api, "listTickets">["tickets"][number];
type Comment = ApiResponse<typeof api, "listComments">["comments"][number];
type Priority = Ticket["priority"];
type Status = Ticket["status"];

// Default categories from the Android app (Settings.kt Category.DEFAULTS).
const CATEGORIES: { name: string; icon: string; subs: string[] }[] = [
  { name: "Hardware", icon: "💻", subs: ["Laptop / Desktop", "Monitor", "Keyboard / Mouse", "Phone", "Other"] },
  { name: "Software", icon: "🧩", subs: ["Installation", "Crash / Error", "License", "Update", "Other"] },
  { name: "Network", icon: "📶", subs: ["Wi-Fi", "LAN / Cable", "VPN", "Internet slow", "Other"] },
  { name: "Email", icon: "✉️", subs: ["Cannot send / receive", "Outlook", "Spam / Phishing", "Mailbox full", "Other"] },
  { name: "Printer", icon: "🖨️", subs: ["Not printing", "Paper jam", "Toner / Ink", "Scanner", "Other"] },
  { name: "Access / Password", icon: "🔐", subs: ["Password reset", "Account locked", "New access", "Shared drive", "Other"] },
  { name: "ERP", icon: "📊", subs: ["Login", "Report", "Data correction", "Other"] },
  { name: "Item Request", icon: "📦", subs: ["Mouse", "Keyboard", "Monitor", "PC", "Laptop", "RAM", "SSD", "HDD", "Data Cable", "USB Hub", "Type-C Cable", "LAN Cable", "Android Charger", "Tab", "LAN Phone", "Scanner", "Printer Head", "Speaker", "PA System", "Camera", "Conferencing Camera", "Laptop Bag", "Wi-Fi Router", "Headphone / Headset", "Pen Drive", "Toner / Cartridge", "UPS", "Multi-plug", "Other"] },
  { name: "Other", icon: "✨", subs: [] },
];

const QUICK = [
  { label: "🖨️ Printer not working", category: "Printer", sub: "Not printing", title: "Printer not working" },
  { label: "📶 No internet", category: "Network", sub: "Internet slow", title: "No internet connection" },
  { label: "🔐 Password reset", category: "Access / Password", sub: "Password reset", title: "Password reset needed" },
  { label: "💻 PC very slow", category: "Hardware", sub: "Laptop / Desktop", title: "PC is very slow" },
  { label: "✉️ Email problem", category: "Email", sub: "Cannot send / receive", title: "Email problem" },
  { label: "📦 Need an item", category: "Item Request", sub: "", title: "" },
];

const STATUS_LABEL: Record<Status, string> = {
  NEW: "New", ASSIGNED: "Assigned", IN_PROGRESS: "In Progress",
  ON_HOLD_USER: "Waiting for User", ON_HOLD_PARTS: "Waiting for Parts",
  RESOLVED: "Resolved", CLOSED: "Closed", REOPENED: "Reopened",
};
const OPEN: Status[] = ["NEW", "ASSIGNED", "IN_PROGRESS", "ON_HOLD_USER", "ON_HOLD_PARTS", "REOPENED"];

const fmt = (iso: string) =>
  new Intl.DateTimeFormat("en-GB", { timeZone: "Asia/Dhaka", day: "2-digit", month: "short", hour: "numeric", minute: "2-digit", hour12: true }).format(new Date(iso));

function slaInfo(t: Ticket, now: number): { text: string; tone: "ok" | "warn" | "bad" | "done" } {
  if (t.status === "RESOLVED" || t.status === "CLOSED") {
    const met = t.resolvedAt ? new Date(t.resolvedAt).getTime() <= new Date(t.slaResolveDueAt).getTime() : true;
    return { text: met ? "SLA met ✓" : "SLA missed", tone: met ? "done" : "bad" };
  }
  const ms = new Date(t.slaResolveDueAt).getTime() - now;
  const abs = Math.abs(ms);
  const h = Math.floor(abs / 3_600_000);
  const m = Math.floor((abs % 3_600_000) / 60_000);
  const span = h >= 24 ? `${Math.floor(h / 24)}d ${h % 24}h` : h > 0 ? `${h}h ${m}m` : `${m}m`;
  if (ms < 0) return { text: `SLA breached by ${span}`, tone: "bad" };
  return { text: `SLA: ${span} left`, tone: ms < 2 * 3_600_000 ? "warn" : "ok" };
}

const prioStyle: Record<Priority, string> = {
  CRITICAL: "bg-red-600 text-white",
  HIGH: "bg-orange-500 text-white",
  MEDIUM: "bg-violet-600 text-white",
  LOW: "bg-slate-400 text-white",
};

export function App() {
  const [mode, setMode] = useState<"staff" | "admin">("staff");
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [notice, setNotice] = useState("");
  const queryClient = useQueryClient();
  const ticketsQ = useQuery({ queryKey: ["tickets"], queryFn: () => api.listTickets({}) });
  const tickets = ticketsQ.data?.tickets ?? [];
  const isAdmin = ticketsQ.data?.isAdmin ?? false;
  const selected = tickets.find((t) => t.id === selectedId) ?? null;
  const invalidate = () => queryClient.invalidateQueries({ queryKey: ["tickets"] });

  const dark = mode === "admin";
  return (
    <div className={`min-h-screen ${dark ? "bg-[#0b0f1e] text-slate-100" : "bg-[var(--bg)] text-[var(--text)]"}`}>
      <SafeAreaTopScrim backgroundColor={dark ? "#0b0f1e" : "#faf7ff"} />
      <main className="mx-auto w-full max-w-6xl px-4 pb-10">
        <header className="flex flex-wrap items-center gap-3 pt-5 pb-4">
          <div className="mr-auto">
            <p className={`text-2xl font-extrabold tracking-tight ${dark ? "text-white" : ""}`}>
              BGL-IT <span className="bg-gradient-to-r from-violet-600 via-pink-500 to-orange-500 bg-clip-text text-transparent">Help</span>
            </p>
            <p className={`text-sm ${dark ? "text-slate-400" : "text-[var(--dim)]"}`}>
              {dark ? "Admin command centre" : "IT support — ticket করুন, আমরা দেখছি"} · Baridhi Garments Limited
            </p>
          </div>
          {isAdmin && (
          <div className={`flex rounded-full p-1 ${dark ? "bg-slate-800" : "bg-violet-100"}`} role="tablist" aria-label="View mode">
            {(["staff", "admin"] as const).map((m) => (
              <button key={m} role="tab" aria-selected={mode === m}
                onClick={() => { setMode(m); setSelectedId(null); }}
                className={`rounded-full px-4 py-2 text-sm font-bold capitalize transition ${
                  mode === m
                    ? m === "admin" ? "bg-cyan-400 text-slate-900" : "bg-gradient-to-r from-violet-600 to-pink-500 text-white"
                    : dark ? "text-slate-300" : "text-violet-700"
                }`}>
                {m === "staff" ? "🧑 Staff" : "🛠️ Admin"}
              </button>
            ))}
          </div>
          )}
        </header>

        {notice && (
          <p role="status" className={`mb-4 rounded-2xl px-4 py-3 text-sm font-semibold ${dark ? "bg-cyan-400/15 text-cyan-200" : "bg-emerald-50 text-emerald-800 border border-emerald-200"}`}>
            {notice}
          </p>
        )}
        {ticketsQ.isPending && <p className="py-10 text-center text-sm opacity-70">Loading tickets…</p>}
        {ticketsQ.error && (
          <p className="py-10 text-center text-sm text-red-500">
            Tickets could not be loaded. <button className="font-bold underline" onClick={() => ticketsQ.refetch()}>Try again</button>
          </p>
        )}

        {!ticketsQ.isPending && !selected && (
          mode === "staff"
            ? <StaffView tickets={tickets} onOpen={setSelectedId} onCreated={(t) => { invalidate(); setNotice(`✅ Ticket ${t.number} created. IT team will respond within the SLA time.`); }} />
            : <AdminView tickets={tickets} onOpen={setSelectedId} />
        )}
        {selected && (
          <TicketDetail
            ticket={selected} dark={dark}
            onBack={() => setSelectedId(null)}
            onChanged={() => { invalidate(); }}
            onNotice={setNotice}
          />
        )}

        <footer className={`mt-10 text-center text-xs ${dark ? "text-slate-500" : "text-[var(--dim)]"}`}>
          © 2026 K/Arifur Rahman · BGL-IT Help Web
        </footer>
      </main>
    </div>
  );
}

/* ---------------- Staff ---------------- */

function StaffView({ tickets, onOpen, onCreated }: {
  tickets: Ticket[]; onOpen: (id: number) => void; onCreated: (t: Ticket) => void;
}) {
  const [name, setName] = useState(() => localStorage.getItem("bgl-name") ?? "");
  const [department, setDepartment] = useState(() => localStorage.getItem("bgl-dept") ?? "");
  const [contact, setContact] = useState("");
  const [category, setCategory] = useState("Hardware");
  const [sub, setSub] = useState("");
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [priority, setPriority] = useState<Priority>("MEDIUM");
  const [assetTag, setAssetTag] = useState("");
  const [error, setError] = useState("");
  const [search, setSearch] = useState("");
  const now = Date.now();

  const create = useMutation({
    mutationFn: () => api.createTicket({
      title: title.trim(), description: description.trim(), category, subCategory: sub,
      priority, requesterName: name.trim(), department: department.trim(),
      contact: contact.trim(), assetTag: assetTag.trim(),
    }),
    onSuccess: ({ ticket }) => {
      localStorage.setItem("bgl-name", name.trim());
      localStorage.setItem("bgl-dept", department.trim());
      setTitle(""); setDescription(""); setSub(""); setAssetTag(""); setError("");
      onCreated(ticket);
    },
    onError: (e) => setError(e instanceof Error ? e.message : "Ticket could not be created."),
  });

  const submit = () => {
    if (!name.trim()) { setError("Please write your name — নাম লিখুন।"); return; }
    if (!title.trim()) { setError("Please write the problem in one line — সমস্যাটা এক লাইনে লিখুন।"); return; }
    create.mutate();
  };

  const mine = tickets.filter((t) =>
    !search.trim() ||
    `${t.number} ${t.title} ${t.requesterName} ${t.category}`.toLowerCase().includes(search.trim().toLowerCase()));

  const inputCls = "w-full rounded-xl border border-[var(--border)] bg-white px-3 py-2.5 text-base outline-none focus:border-violet-500";
  const cat = CATEGORIES.find((c) => c.name === category);

  return (
    <div className="grid gap-6 lg:grid-cols-[1.15fr_1fr]">
      <section aria-label="Raise a ticket" className="rounded-3xl bg-white p-5 shadow-sm border border-[var(--border)]">
        <h2 className="text-lg font-extrabold">New ticket <span className="text-sm font-semibold text-[var(--dim)]">— under a minute</span></h2>

        <div className="mt-4 flex flex-wrap gap-2">
          {QUICK.map((q) => (
            <button key={q.label} onClick={() => { setCategory(q.category); setSub(q.sub); if (q.title) setTitle(q.title); }}
              className="rounded-full bg-violet-50 border border-violet-200 px-3 py-1.5 text-sm font-semibold text-violet-800 active:scale-95 transition">
              {q.label}
            </button>
          ))}
        </div>

        <div className="mt-4 grid grid-cols-3 gap-2" role="radiogroup" aria-label="Category">
          {CATEGORIES.map((c) => (
            <button key={c.name} role="radio" aria-checked={category === c.name}
              onClick={() => { setCategory(c.name); setSub(""); }}
              className={`rounded-2xl border-2 px-2 py-3 text-center transition active:scale-95 ${
                category === c.name
                  ? "border-violet-600 bg-gradient-to-br from-violet-600 to-pink-500 text-white shadow-md"
                  : "border-[var(--border)] bg-white hover:border-violet-300"
              }`}>
              <span className="block text-2xl" aria-hidden>{c.icon}</span>
              <span className="mt-1 block text-xs font-bold leading-tight">{c.name}</span>
            </button>
          ))}
        </div>

        {cat && cat.subs.length > 0 && (
          <div className="mt-3">
            <label htmlFor="sub" className="text-sm font-bold">Narrow it down</label>
            <select id="sub" value={sub} onChange={(e) => setSub(e.target.value)} className={`${inputCls} mt-1`}>
              <option value="">— select (optional) —</option>
              {cat.subs.map((s) => <option key={s} value={s}>{s}</option>)}
            </select>
          </div>
        )}

        <div className="mt-3">
          <label htmlFor="title" className="text-sm font-bold">
            {category === "Item Request" ? "What do you need?" : "Problem in one line *"}
          </label>
          <input id="title" {...FIELDS.createTicket.title} value={title} onChange={(e) => setTitle(e.target.value)}
            placeholder={category === "Item Request" ? "e.g. Need a wireless mouse" : "e.g. Printer showing paper jam"}
            className={`${inputCls} mt-1`} />
        </div>
        <div className="mt-3">
          <label htmlFor="desc" className="text-sm font-bold">Details <span className="font-medium text-[var(--dim)]">(optional)</span></label>
          <textarea id="desc" {...FIELDS.createTicket.description} value={description} onChange={(e) => setDescription(e.target.value)} rows={3}
            placeholder="What happened? When did it start? Any error message?"
            className={`${inputCls} mt-1`} />
        </div>

        <div className="mt-3">
          <span className="text-sm font-bold" id="urgency-label">How urgent?</span>
          <div className="mt-1 grid grid-cols-4 gap-2" role="radiogroup" aria-labelledby="urgency-label">
            {(["LOW", "MEDIUM", "HIGH", "CRITICAL"] as Priority[]).map((p) => (
              <button key={p} role="radio" aria-checked={priority === p} onClick={() => setPriority(p)}
                className={`rounded-xl border-2 py-2 text-xs font-extrabold capitalize transition active:scale-95 ${
                  priority === p ? `${prioStyle[p]} border-transparent` : "border-[var(--border)] bg-white"
                }`}>
                {p.toLowerCase()}
              </button>
            ))}
          </div>
          <p className="mt-1 text-xs text-[var(--dim)]">SLA target: Critical 4h · High 8h · Medium 24h · Low 72h</p>
        </div>

        <div className="mt-3 grid gap-3 sm:grid-cols-2">
          <div>
            <label htmlFor="name" className="text-sm font-bold">Your name *</label>
            <input id="name" {...FIELDS.createTicket.requesterName} value={name} onChange={(e) => setName(e.target.value)} className={`${inputCls} mt-1`} placeholder="Full name" />
          </div>
          <div>
            <label htmlFor="dept" className="text-sm font-bold">Department</label>
            <input id="dept" {...FIELDS.createTicket.department} value={department} onChange={(e) => setDepartment(e.target.value)} className={`${inputCls} mt-1`} placeholder="e.g. Sewing, IE, HR" />
          </div>
          <div>
            <label htmlFor="contact" className="text-sm font-bold">Contact / extension</label>
            <input id="contact" {...FIELDS.createTicket.contact} value={contact} onChange={(e) => setContact(e.target.value)} className={`${inputCls} mt-1`} placeholder="Mobile or IP phone ext." />
          </div>
          <div>
            <label htmlFor="asset" className="text-sm font-bold">Asset tag</label>
            <input id="asset" {...FIELDS.createTicket.assetTag} value={assetTag} onChange={(e) => setAssetTag(e.target.value)} className={`${inputCls} mt-1`} placeholder="If the device has a tag" />
          </div>
        </div>

        {error && <p role="alert" className="mt-3 rounded-xl bg-red-50 border border-red-200 px-3 py-2 text-sm font-semibold text-red-700">{error}</p>}
        <button onClick={submit} disabled={create.isPending}
          className="mt-4 w-full rounded-2xl bg-gradient-to-r from-violet-600 via-pink-500 to-orange-500 py-3.5 text-base font-extrabold text-white shadow-md transition active:scale-[0.98] disabled:opacity-60">
          {create.isPending ? "Sending…" : "🚀 Send ticket to IT"}
        </button>
      </section>

      <section aria-label="Tickets">
        <div className="flex items-center gap-2">
          <h2 className="mr-auto text-lg font-extrabold">Tickets</h2>
          <input aria-label="Search tickets" value={search} onChange={(e) => setSearch(e.target.value)}
            placeholder="Search number, name…" className="w-48 rounded-xl border border-[var(--border)] bg-white px-3 py-2 text-sm outline-none focus:border-violet-500" />
        </div>
        {mine.length === 0 && (
          <div className="mt-4 rounded-3xl border border-dashed border-violet-300 bg-white/60 p-8 text-center">
            <p className="text-4xl" aria-hidden>🎫</p>
            <p className="mt-2 font-bold">No tickets yet</p>
            <p className="text-sm text-[var(--dim)]">Raise the first one — it takes under a minute.</p>
          </div>
        )}
        <ul className="mt-3 space-y-2">
          {mine.map((t) => <TicketRow key={t.id} t={t} now={now} dark={false} onOpen={onOpen} />)}
        </ul>
      </section>
    </div>
  );
}

/* ---------------- Admin ---------------- */

function AdminView({ tickets, onOpen }: { tickets: Ticket[]; onOpen: (id: number) => void }) {
  const [filter, setFilter] = useState<"open" | "all" | "breached" | "resolved">("open");
  const [search, setSearch] = useState("");
  const now = Date.now();

  const open = tickets.filter((t) => OPEN.includes(t.status));
  const breached = open.filter((t) => new Date(t.slaResolveDueAt).getTime() < now);
  const critical = open.filter((t) => t.priority === "CRITICAL" || t.priority === "HIGH");
  const todayKey = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Dhaka" }).format(new Date());
  const resolvedToday = tickets.filter((t) => t.resolvedAt &&
    new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Dhaka" }).format(new Date(t.resolvedAt)) === todayKey);
  const rated = tickets.filter((t) => t.rating);
  const avgRating = rated.length ? (rated.reduce((s, t) => s + (t.rating ?? 0), 0) / rated.length).toFixed(1) : "—";

  const shown = tickets.filter((t) => {
    if (filter === "open" && !OPEN.includes(t.status)) return false;
    if (filter === "breached" && !breached.includes(t)) return false;
    if (filter === "resolved" && OPEN.includes(t.status)) return false;
    if (search.trim() && !`${t.number} ${t.title} ${t.requesterName} ${t.category} ${t.assignee}`.toLowerCase().includes(search.trim().toLowerCase())) return false;
    return true;
  }).sort((a, b) => new Date(a.slaResolveDueAt).getTime() - new Date(b.slaResolveDueAt).getTime());

  const exportCsv = () => {
    const head = "Number,Title,Category,Sub-category,Priority,Status,Requester,Department,Assignee,Created,SLA resolve due,Resolved,Rating";
    const esc = (v: string | number | null) => `"${String(v ?? "").replaceAll('"', '""')}"`;
    const rows = tickets.map((t) => [t.number, t.title, t.category, t.subCategory, t.priority, STATUS_LABEL[t.status],
      t.requesterName, t.department, t.assignee, fmt(t.createdAt), fmt(t.slaResolveDueAt),
      t.resolvedAt ? fmt(t.resolvedAt) : "", t.rating ?? ""].map(esc).join(","));
    const blob = new Blob([[head, ...rows].join("\n")], { type: "text/csv" });
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = "bgl-it-tickets.csv";
    a.click();
    URL.revokeObjectURL(a.href);
  };

  const stats: [string, string | number, string][] = [
    ["Open tickets", open.length, "text-cyan-300"],
    ["Critical / High", critical.length, "text-orange-300"],
    ["SLA breached", breached.length, "text-red-400"],
    ["Resolved today", resolvedToday.length, "text-emerald-300"],
    ["Avg rating", avgRating === "—" ? "—" : `${avgRating} ★`, "text-amber-300"],
  ];

  return (
    <div>
      <div className="grid grid-cols-2 gap-2 sm:grid-cols-5">
        {stats.map(([label, value, cls]) => (
          <div key={label} className="rounded-2xl border border-slate-700/60 bg-slate-900/80 px-4 py-3">
            <p className={`text-2xl font-extrabold ${cls}`}>{value}</p>
            <p className="text-xs font-semibold text-slate-400">{label}</p>
          </div>
        ))}
      </div>

      <div className="mt-4 flex flex-wrap items-center gap-2">
        {(["open", "breached", "resolved", "all"] as const).map((f) => (
          <button key={f} onClick={() => setFilter(f)} aria-pressed={filter === f}
            className={`rounded-full px-3.5 py-1.5 text-sm font-bold capitalize transition ${
              filter === f ? "bg-cyan-400 text-slate-900" : "bg-slate-800 text-slate-300"}`}>
            {f === "breached" ? "⚠️ SLA breached" : f}
          </button>
        ))}
        <input aria-label="Search queue" value={search} onChange={(e) => setSearch(e.target.value)}
          placeholder="Search queue…" className="ml-auto w-44 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-white outline-none focus:border-cyan-400" />
        <button onClick={exportCsv} disabled={tickets.length === 0}
          className="rounded-xl bg-slate-800 px-3.5 py-2 text-sm font-bold text-cyan-300 disabled:opacity-40">
          ⬇️ CSV
        </button>
      </div>

      {shown.length === 0 && (
        <div className="mt-6 rounded-3xl border border-dashed border-slate-700 p-10 text-center">
          <p className="text-4xl" aria-hidden>🛰️</p>
          <p className="mt-2 font-bold text-slate-200">Queue is clear</p>
          <p className="text-sm text-slate-400">No tickets match this view.</p>
        </div>
      )}
      <ul className="mt-3 space-y-2">
        {shown.map((t) => <TicketRow key={t.id} t={t} now={now} dark onOpen={onOpen} />)}
      </ul>
    </div>
  );
}

function TicketRow({ t, now, dark, onOpen }: { t: Ticket; now: number; dark: boolean; onOpen: (id: number) => void }) {
  const sla = slaInfo(t, now);
  const slaCls = sla.tone === "bad" ? "text-red-500" : sla.tone === "warn" ? "text-amber-500" : dark ? "text-slate-400" : "text-[var(--dim)]";
  return (
    <li>
      <button onClick={() => onOpen(t.id)}
        className={`w-full rounded-2xl border p-3.5 text-left transition active:scale-[0.99] ${
          dark ? "border-slate-700/60 bg-slate-900/80 hover:border-cyan-400/60" : "border-[var(--border)] bg-white shadow-sm hover:border-violet-300"}`}>
        <span className="flex items-center gap-2">
          <span className={`rounded-md px-1.5 py-0.5 text-[11px] font-extrabold ${prioStyle[t.priority]}`}>{t.priority}</span>
          <span className={`text-xs font-bold ${dark ? "text-cyan-300" : "text-violet-700"}`}>{t.number}</span>
          <span className={`ml-auto rounded-full px-2 py-0.5 text-[11px] font-bold ${
            t.status === "RESOLVED" || t.status === "CLOSED"
              ? "bg-emerald-500/15 text-emerald-500"
              : t.status === "NEW" || t.status === "REOPENED"
                ? "bg-pink-500/15 text-pink-500" : "bg-amber-500/15 text-amber-500"}`}>
            {STATUS_LABEL[t.status]}
          </span>
        </span>
        <span className="mt-1.5 block font-bold leading-snug">{t.title}</span>
        <span className={`mt-1 flex flex-wrap gap-x-3 text-xs ${dark ? "text-slate-400" : "text-[var(--dim)]"}`}>
          <span>{CATEGORIES.find((c) => c.name === t.category)?.icon ?? "🎫"} {t.category}{t.subCategory ? ` · ${t.subCategory}` : ""}</span>
          <span>👤 {t.requesterName}{t.department ? ` (${t.department})` : ""}</span>
          {t.assignee && <span>🛠️ {t.assignee}</span>}
          <span>🕐 {fmt(t.createdAt)}</span>
          <span className={`font-bold ${slaCls}`}>{sla.text}</span>
          {t.rating ? <span>{"★".repeat(t.rating)}</span> : null}
        </span>
      </button>
    </li>
  );
}

/* ---------------- Detail ---------------- */

function TicketDetail({ ticket: t, dark, onBack, onChanged, onNotice }: {
  ticket: Ticket; dark: boolean; onBack: () => void; onChanged: () => void; onNotice: (s: string) => void;
}) {
  const queryClient = useQueryClient();
  const [message, setMessage] = useState("");
  const [internal, setInternal] = useState(false);
  const [assignee, setAssignee] = useState(t.assignee);
  const [error, setError] = useState("");
  const [confirmDelete, setConfirmDelete] = useState(false);
  const now = Date.now();
  const sla = slaInfo(t, now);

  const commentsQ = useQuery({
    queryKey: ["comments", t.id],
    queryFn: () => api.listComments({ ticketId: t.id }),
  });
  const comments: Comment[] = (commentsQ.data?.comments ?? []).filter((c) => dark || !c.internal);

  const refresh = () => {
    onChanged();
    queryClient.invalidateQueries({ queryKey: ["comments", t.id] });
  };
  const fail = (e: unknown) => setError(e instanceof Error ? e.message : "Something went wrong. Try again.");

  const update = useMutation({
    mutationFn: (args: { status?: Status; assignee?: string; priority?: Priority }) =>
      api.updateTicket({ id: t.id, ...args }),
    onSuccess: () => { setError(""); refresh(); },
    onError: fail,
  });
  const send = useMutation({
    mutationFn: () => api.addComment({
      ticketId: t.id,
      author: dark ? "IT Admin" : t.requesterName,
      role: dark ? "ADMIN" : "USER",
      body: message.trim(), internal: dark && internal,
    }),
    onSuccess: () => { setMessage(""); setError(""); refresh(); },
    onError: fail,
  });
  const rate = useMutation({
    mutationFn: (rating?: number) => api.rateTicket({ id: t.id, rating }),
    onSuccess: () => { refresh(); onNotice(`🎉 Thanks! Ticket ${t.number} closed.`); },
    onError: fail,
  });
  const del = useMutation({
    mutationFn: () => api.deleteTicket({ id: t.id }),
    onSuccess: () => { refresh(); onBack(); onNotice(`Ticket ${t.number} deleted.`); },
    onError: fail,
  });

  const steps = ["New", "Assigned", "In Progress", "Resolved", "Closed"];
  const stepIdx = t.status === "NEW" || t.status === "REOPENED" ? 0
    : t.status === "ASSIGNED" ? 1
    : t.status === "RESOLVED" ? 3
    : t.status === "CLOSED" ? 4 : 2;

  const panel = dark ? "border-slate-700/60 bg-slate-900/80" : "border-[var(--border)] bg-white shadow-sm";
  const dim = dark ? "text-slate-400" : "text-[var(--dim)]";

  return (
    <div className="mx-auto max-w-3xl">
      <button onClick={onBack} className={`mb-3 rounded-full px-3 py-1.5 text-sm font-bold ${dark ? "bg-slate-800 text-cyan-300" : "bg-violet-100 text-violet-800"}`}>
        ← All tickets
      </button>

      <section className={`rounded-3xl border p-5 ${panel}`}>
        <div className="flex flex-wrap items-center gap-2">
          <span className={`rounded-md px-1.5 py-0.5 text-[11px] font-extrabold ${prioStyle[t.priority]}`}>{t.priority}</span>
          <span className={`text-sm font-bold ${dark ? "text-cyan-300" : "text-violet-700"}`}>{t.number}</span>
          <span className={`ml-auto text-sm font-extrabold ${sla.tone === "bad" ? "text-red-500" : sla.tone === "warn" ? "text-amber-500" : "text-emerald-500"}`}>{sla.text}</span>
        </div>
        <h2 className="mt-2 text-xl font-extrabold leading-snug">{t.title}</h2>
        {t.description && <p className={`mt-2 whitespace-pre-wrap text-sm ${dim}`}>{t.description}</p>}

        <div className="mt-5 flex items-center" aria-label={`Progress: ${STATUS_LABEL[t.status]}`}>
          {steps.map((s, i) => (
            <div key={s} className="flex flex-1 items-center last:flex-none">
              <div className="flex flex-col items-center">
                <span className={`flex h-7 w-7 items-center justify-center rounded-full text-xs font-extrabold ${
                  i <= stepIdx ? "bg-gradient-to-br from-violet-600 to-pink-500 text-white" : dark ? "bg-slate-700 text-slate-400" : "bg-violet-100 text-violet-400"}`}>
                  {i < stepIdx ? "✓" : i + 1}
                </span>
                <span className={`mt-1 whitespace-nowrap text-[10px] font-bold ${i <= stepIdx ? "" : dim}`}>{s}</span>
              </div>
              {i < steps.length - 1 && <span className={`mx-1 mb-4 h-1 flex-1 rounded ${i < stepIdx ? "bg-pink-500" : dark ? "bg-slate-700" : "bg-violet-100"}`} />}
            </div>
          ))}
        </div>
        {(t.status === "ON_HOLD_USER" || t.status === "ON_HOLD_PARTS" || t.status === "REOPENED") && (
          <p className="mt-2 text-center text-sm font-bold text-amber-500">{STATUS_LABEL[t.status]}</p>
        )}

        <dl className={`mt-4 grid grid-cols-2 gap-x-4 gap-y-2 text-sm sm:grid-cols-3`}>
          {[
            ["Category", `${t.category}${t.subCategory ? ` · ${t.subCategory}` : ""}`],
            ["Requester", `${t.requesterName}${t.department ? ` (${t.department})` : ""}`],
            ["Contact", t.contact || "—"],
            ["Asset tag", t.assetTag || "—"],
            ["Assigned to", t.assignee || "Not assigned yet"],
            ["Raised", fmt(t.createdAt)],
            ["First response", t.firstResponseAt ? fmt(t.firstResponseAt) : "Waiting…"],
            ["SLA resolve by", fmt(t.slaResolveDueAt)],
            ["Reopened", String(t.reopenCount)],
          ].map(([k, v]) => (
            <div key={k}>
              <dt className={`text-xs font-bold uppercase tracking-wide ${dim}`}>{k}</dt>
              <dd className="font-semibold">{v}</dd>
            </div>
          ))}
        </dl>

        {!dark && t.status === "RESOLVED" && (
          <div className="mt-5 rounded-2xl bg-emerald-50 border border-emerald-200 p-4 text-center">
            <p className="font-extrabold text-emerald-800">IT says it's fixed — is it working now?</p>
            <div className="mt-2 flex justify-center gap-1" aria-label="Rate the fix">
              {[1, 2, 3, 4, 5].map((n) => (
                <button key={n} aria-label={`Confirm fixed, ${n} stars`} onClick={() => rate.mutate(n)}
                  className="text-3xl text-amber-400 transition active:scale-125">★</button>
              ))}
            </div>
            <div className="mt-2 flex justify-center gap-2">
              <button onClick={() => rate.mutate(undefined)} className="rounded-xl bg-emerald-600 px-4 py-2 text-sm font-bold text-white">✓ Yes, fixed</button>
              <button onClick={() => update.mutate({ status: "REOPENED" })} className="rounded-xl bg-white border border-red-300 px-4 py-2 text-sm font-bold text-red-600">Still broken — reopen</button>
            </div>
          </div>
        )}
        {!dark && t.status === "CLOSED" && t.rating ? (
          <p className="mt-4 text-center text-amber-500 text-lg">{"★".repeat(t.rating)}<span className="text-sm font-bold text-emerald-600"> · Closed</span></p>
        ) : null}
      </section>

      {dark && (
        <section className={`mt-4 rounded-3xl border p-5 ${panel}`} aria-label="Admin controls">
          <h3 className="font-extrabold text-cyan-300">Admin controls</h3>
          <div className="mt-3 flex flex-wrap gap-2">
            {(Object.keys(STATUS_LABEL) as Status[]).map((s) => (
              <button key={s} onClick={() => update.mutate({ status: s })} aria-pressed={t.status === s}
                disabled={update.isPending}
                className={`rounded-full px-3 py-1.5 text-xs font-bold transition ${
                  t.status === s ? "bg-cyan-400 text-slate-900" : "bg-slate-800 text-slate-200 hover:bg-slate-700"}`}>
                {STATUS_LABEL[s]}
              </button>
            ))}
          </div>
          <div className="mt-4 grid gap-3 sm:grid-cols-2">
            <div>
              <label htmlFor="assignee" className="text-sm font-bold">Assign to</label>
              <div className="mt-1 flex gap-2">
                <input id="assignee" {...FIELDS.updateTicket.assignee} value={assignee} onChange={(e) => setAssignee(e.target.value)}
                  placeholder="IT person name" className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white outline-none focus:border-cyan-400" />
                <button onClick={() => update.mutate({ assignee: assignee.trim(), status: t.status === "NEW" && assignee.trim() ? "ASSIGNED" : undefined })}
                  className="shrink-0 rounded-xl bg-cyan-400 px-4 font-bold text-slate-900">Save</button>
              </div>
            </div>
            <div>
              <label htmlFor="prio" className="text-sm font-bold">Priority</label>
              <select id="prio" value={t.priority}
                onChange={(e) => update.mutate({ priority: e.target.value as Priority })}
                className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2.5 text-white outline-none focus:border-cyan-400">
                {(["LOW", "MEDIUM", "HIGH", "CRITICAL"] as Priority[]).map((p) => <option key={p} value={p}>{p}</option>)}
              </select>
            </div>
          </div>
          {confirmDelete ? (
            <span className="mt-4 flex items-center gap-3 text-sm font-bold">
              <span className="text-red-400">Delete {t.number} permanently?</span>
              <button onClick={() => del.mutate()} className="rounded-lg bg-red-600 px-3 py-1.5 text-white">Yes, delete</button>
              <button onClick={() => setConfirmDelete(false)} className="rounded-lg bg-slate-800 px-3 py-1.5 text-slate-200">Cancel</button>
            </span>
          ) : (
            <button onClick={() => setConfirmDelete(true)}
              className="mt-4 text-sm font-bold text-red-400 underline">Delete ticket</button>
          )}
        </section>
      )}

      <section className={`mt-4 rounded-3xl border p-5 ${panel}`} aria-label="Messages">
        <h3 className="font-extrabold">{dark ? "Conversation & notes" : "Chat with IT"}</h3>
        {commentsQ.isPending && <p className={`mt-3 text-sm ${dim}`}>Loading messages…</p>}
        {!commentsQ.isPending && comments.length === 0 && (
          <p className={`mt-3 text-sm ${dim}`}>No messages yet. {dark ? "Reply to the requester below." : "IT will reply here."}</p>
        )}
        <ul className="mt-3 space-y-2">
          {comments.map((c) => (
            <li key={c.id} className={`flex ${c.role === "ADMIN" ? "justify-start" : "justify-end"}`}>
              <div className={`max-w-[85%] rounded-2xl px-3.5 py-2.5 text-sm ${
                c.internal
                  ? "bg-amber-400/15 border border-amber-400/40 text-amber-200"
                  : c.role === "ADMIN"
                    ? dark ? "bg-cyan-400/15 text-cyan-50" : "bg-violet-100 text-violet-900"
                    : dark ? "bg-slate-800 text-slate-100" : "bg-gradient-to-br from-violet-600 to-pink-500 text-white"}`}>
                <p className="text-xs font-extrabold opacity-80">
                  {c.internal ? "🔒 Internal note · " : ""}{c.author} · {fmt(c.createdAt)}
                </p>
                <p className="mt-0.5 whitespace-pre-wrap">{c.body}</p>
              </div>
            </li>
          ))}
        </ul>

        <div className="mt-4">
          <label htmlFor="msg" className="sr-only">Write a message</label>
          <textarea id="msg" {...FIELDS.addComment.body} value={message} onChange={(e) => setMessage(e.target.value)} rows={2}
            placeholder={dark ? "Reply to requester…" : "Write to IT…"}
            className={`w-full rounded-xl border px-3 py-2.5 outline-none ${
              dark ? "border-slate-700 bg-slate-900 text-white focus:border-cyan-400" : "border-[var(--border)] bg-white focus:border-violet-500"}`} />
          {dark && (
            <label className="mt-2 flex items-center gap-2 text-sm font-semibold text-amber-300">
              <input type="checkbox" checked={internal} onChange={(e) => setInternal(e.target.checked)} className="h-4 w-4" />
              Internal note (requester won't see this)
            </label>
          )}
          {error && <p role="alert" className="mt-2 text-sm font-semibold text-red-500">{error}</p>}
          <button
            onClick={() => { if (!message.trim()) { setError("Write a message first."); return; } send.mutate(); }}
            disabled={send.isPending}
            className={`mt-2 w-full rounded-2xl py-3 font-extrabold transition active:scale-[0.98] disabled:opacity-60 ${
              dark ? "bg-cyan-400 text-slate-900" : "bg-gradient-to-r from-violet-600 to-pink-500 text-white"}`}>
            {send.isPending ? "Sending…" : internal && dark ? "🔒 Save internal note" : "Send message"}
          </button>
        </div>
      </section>
    </div>
  );
}
