import Link from "next/link";
import {
  ArrowRight,
  Database,
  LayoutDashboard,
  Lock,
  Radio,
  Send,
  ShieldCheck,
  Users,
} from "lucide-react";

const serviceRules = [
  {
    code: "SERVICE_1",
    name: "Service 1",
    mandatory: ["Provider 1"],
    pool: ["Provider 2", "Provider 3", "Provider 4"],
    poolPick: 2,
    accent: "border-indigo-200 bg-indigo-50/40",
    pill: "bg-indigo-100 text-indigo-700",
  },
  {
    code: "SERVICE_2",
    name: "Service 2",
    mandatory: ["Provider 5"],
    pool: ["Provider 6", "Provider 7", "Provider 8"],
    poolPick: 2,
    accent: "border-emerald-200 bg-emerald-50/40",
    pill: "bg-emerald-100 text-emerald-700",
  },
  {
    code: "SERVICE_3",
    name: "Service 3",
    mandatory: ["Provider 1", "Provider 4"],
    pool: [
      "Provider 2",
      "Provider 3",
      "Provider 5",
      "Provider 6",
      "Provider 7",
      "Provider 8",
    ],
    poolPick: 1,
    accent: "border-amber-200 bg-amber-50/40",
    pill: "bg-amber-100 text-amber-800",
  },
];

const features = [
  {
    icon: Lock,
    title: "Pessimistic Row Locking",
    description:
      "SELECT ... FOR UPDATE in deterministic ascending ID order guarantees zero deadlocks and strict monthly quotas under 20+ simultaneous requests.",
  },
  {
    icon: Users,
    title: "Persistent Round-Robin",
    description:
      "Fair pool allocation backed by a PostgreSQL rotation_index cursor so distribution fairness survives restarts and horizontal scaling.",
  },
  {
    icon: Radio,
    title: "Real-Time SSE Dashboard",
    description:
      "Server-Sent Events stream every allocation, quota reset, retry, and toggle immediately to open dashboard tabs with 5s polling fallback.",
  },
  {
    icon: ShieldCheck,
    title: "HMAC-Verified Idempotent Webhooks",
    description:
      "Constant-time HMAC-SHA256 verification and unique event_id constraints ensure duplicate payment callbacks never double-reset quotas.",
  },
];

export default function HomePage() {
  return (
    <div className="space-y-12">
      {/* Hero */}
      <section className="relative overflow-hidden rounded-3xl border border-slate-200 bg-white px-6 py-12 shadow-sm sm:px-12 sm:py-16">
        <div className="pointer-events-none absolute -right-24 -top-24 h-72 w-72 rounded-full bg-brand-100/60 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-24 -left-16 h-64 w-64 rounded-full bg-indigo-50 blur-3xl" />

        <div className="relative max-w-3xl">
          <span className="inline-flex items-center gap-2 rounded-full border border-brand-200 bg-brand-50 px-3 py-1 text-xs font-semibold text-brand-700">
            <Database className="h-3.5 w-3.5" />
            Transactional PostgreSQL Lead Routing
          </span>
          <h1 className="mt-5 text-4xl font-bold tracking-tight text-slate-900 sm:text-5xl">
            Automatic, fair, and concurrency-safe lead distribution.
          </h1>
          <p className="mt-4 text-lg leading-relaxed text-slate-600">
            Prowider routes every customer enquiry to{" "}
            <strong className="font-semibold text-slate-900">
              exactly 3 distinct providers
            </strong>{" "}
            using mandatory assignment rules, persistent round-robin fairness,
            strict monthly quotas, real-time SSE updates, and idempotent payment
            webhooks.
          </p>

          <div className="mt-8 flex flex-wrap gap-3">
            <Link
              href="/request-service"
              className="inline-flex items-center gap-2 rounded-xl bg-brand-600 px-5 py-3 text-sm font-semibold text-white shadow-sm shadow-brand-600/20 transition hover:bg-brand-700"
            >
              <Send className="h-4 w-4" />
              Request a Service
              <ArrowRight className="h-4 w-4" />
            </Link>
            <Link
              href="/dashboard"
              className="inline-flex items-center gap-2 rounded-xl border border-slate-300 bg-white px-5 py-3 text-sm font-semibold text-slate-800 shadow-sm transition hover:bg-slate-50"
            >
              <LayoutDashboard className="h-4 w-4" />
              Live Provider Dashboard
            </Link>
            <Link
              href="/test-tools"
              className="inline-flex items-center gap-2 rounded-xl border border-slate-200 bg-slate-100 px-5 py-3 text-sm font-semibold text-slate-700 transition hover:bg-slate-200"
            >
              <ShieldCheck className="h-4 w-4" />
              Test Tools
            </Link>
          </div>
        </div>
      </section>

      {/* Distribution Rules */}
      <section className="space-y-4">
        <div>
          <h2 className="text-xl font-bold tracking-tight text-slate-900">
            Deterministic Allocation Rules
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            If any mandatory provider is inactive or hits the monthly quota of
            10 leads, or if the eligible pool is insufficient, the lead is saved
            safely as <code className="rounded bg-slate-200/70 px-1.5 py-0.5 text-xs font-mono">PENDING_ALLOCATION</code>{" "}
            without creating partial assignments.
          </p>
        </div>

        <div className="grid gap-5 md:grid-cols-3">
          {serviceRules.map((rule) => (
            <div
              key={rule.code}
              className={`rounded-2xl border p-6 shadow-sm ${rule.accent}`}
            >
              <div className="flex items-center justify-between">
                <h3 className="text-lg font-bold text-slate-900">{rule.name}</h3>
                <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${rule.pill}`}>
                  {rule.code}
                </span>
              </div>

              <div className="mt-5 space-y-4 text-sm">
                <div>
                  <span className="block text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Mandatory ({rule.mandatory.length})
                  </span>
                  <div className="mt-1.5 flex flex-wrap gap-1.5">
                    {rule.mandatory.map((p) => (
                      <span
                        key={p}
                        className="rounded-lg border border-slate-300 bg-white px-2.5 py-1 text-xs font-semibold text-slate-800 shadow-sm"
                      >
                        {p}
                      </span>
                    ))}
                  </div>
                </div>

                <div>
                  <span className="block text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Round-Robin Pool (pick {rule.poolPick})
                  </span>
                  <div className="mt-1.5 flex flex-wrap gap-1.5">
                    {rule.pool.map((p) => (
                      <span
                        key={p}
                        className="rounded-lg border border-slate-200 bg-white/75 px-2 py-1 text-xs font-medium text-slate-600"
                      >
                        {p}
                      </span>
                    ))}
                  </div>
                </div>
              </div>
            </div>
          ))}
        </div>
      </section>

      {/* Architecture Highlights */}
      <section className="grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
        {features.map((f) => {
          const Icon = f.icon;
          return (
            <div
              key={f.title}
              className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm"
            >
              <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-50 text-brand-600">
                <Icon className="h-5 w-5" />
              </div>
              <h3 className="mt-4 text-sm font-bold text-slate-900">
                {f.title}
              </h3>
              <p className="mt-1.5 text-sm leading-relaxed text-slate-600">
                {f.description}
              </p>
            </div>
          );
        })}
      </section>
    </div>
  );
}
