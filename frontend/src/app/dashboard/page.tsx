"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import {
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  Radio,
  RefreshCw,
  Search,
  Users,
} from "lucide-react";
import { api, API_BASE_URL } from "@/lib/api";
import type { DashboardResponse, ProviderDashboardDto } from "@/lib/types";
import { StatusBadge } from "@/components/StatusBadge";

const PAGE_SIZE = 5;

function formatDate(iso: string) {
  try {
    return new Date(iso).toLocaleString(undefined, {
      month: "short",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    });
  } catch {
    return iso;
  }
}

export default function DashboardPage() {
  const [data, setData] = useState<DashboardResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [searchInput, setSearchInput] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [serviceFilter, setServiceFilter] = useState("");
  const [page, setPage] = useState(0);

  const [sseConnected, setSseConnected] = useState(false);
  const [lastEventLabel, setLastEventLabel] = useState<string | null>(null);

  // Per-provider quick search filter (client-side refinement within current view)
  const [providerSearches, setProviderSearches] = useState<Record<number, string>>({});

  // Debounce global search
  useEffect(() => {
    const t = setTimeout(() => {
      setDebouncedSearch(searchInput.trim());
      setPage(0);
    }, 250);
    return () => clearTimeout(t);
  }, [searchInput]);

  const fetchDashboard = useCallback(async () => {
    try {
      const res = await api.getDashboard({
        search: debouncedSearch,
        serviceCode: serviceFilter,
        page,
        size: PAGE_SIZE,
      });
      setData(res);
      setError(null);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Unable to load provider dashboard."
      );
    } finally {
      setLoading(false);
    }
  }, [debouncedSearch, serviceFilter, page]);

  // Initial + filter-change fetch
  useEffect(() => {
    fetchDashboard();
  }, [fetchDashboard]);

  // Keep latest fetch callback ref for SSE listeners without re-subscribing
  const fetchRef = useRef(fetchDashboard);
  fetchRef.current = fetchDashboard;

  // Real-time SSE connection with automatic reconnect + 5s polling fallback
  useEffect(() => {
    let closed = false;
    let reconnectTimer: ReturnType<typeof setTimeout> | null = null;
    let eventSource: EventSource | null = null;

    function connect() {
      if (closed) return;
      try {
        eventSource = new EventSource(`${API_BASE_URL}/api/events/stream`);

        eventSource.addEventListener("connected", () => {
          if (!closed) setSseConnected(true);
        });

        eventSource.addEventListener("heartbeat", () => {
          if (!closed) setSseConnected(true);
        });

        const handleUpdate = (label: string) => () => {
          setLastEventLabel(`${label} • ${new Date().toLocaleTimeString()}`);
          fetchRef.current();
        };

        eventSource.addEventListener(
          "lead_allocated",
          handleUpdate("Lead allocated")
        );
        eventSource.addEventListener(
          "lead_pending",
          handleUpdate("Lead pending")
        );
        eventSource.addEventListener(
          "quota_reset",
          handleUpdate("Quota reset")
        );
        eventSource.addEventListener(
          "notification_updated",
          handleUpdate("Notification updated")
        );
        eventSource.addEventListener(
          "provider_status_changed",
          handleUpdate("Provider status changed")
        );

        eventSource.onopen = () => {
          if (!closed) setSseConnected(true);
        };

        eventSource.onerror = () => {
          if (closed) return;
          setSseConnected(false);
          eventSource?.close();
          reconnectTimer = setTimeout(connect, 3000);
        };
      } catch {
        setSseConnected(false);
      }
    }

    connect();

    return () => {
      closed = true;
      eventSource?.close();
      if (reconnectTimer) clearTimeout(reconnectTimer);
    };
  }, []);

  // Graceful 5s fallback polling when SSE is disconnected
  useEffect(() => {
    if (sseConnected) return;
    const interval = setInterval(() => {
      fetchRef.current();
    }, 5000);
    return () => clearInterval(interval);
  }, [sseConnected]);

  const maxTotalPages = data
    ? Math.max(1, ...data.providers.map((p) => p.totalPages || 0))
    : 1;

  return (
    <div className="space-y-6">
      {/* Header + SSE status */}
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div>
          <h1 className="text-3xl font-bold tracking-tight text-slate-900">
            Provider Dashboard
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Real-time overview of all 8 providers, monthly quotas, and assigned
            leads.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <div
            className={`inline-flex items-center gap-2 rounded-full border px-3 py-1.5 text-xs font-semibold ${
              sseConnected
                ? "border-emerald-200 bg-emerald-50 text-emerald-700"
                : "border-amber-200 bg-amber-50 text-amber-800"
            }`}
          >
            <Radio
              className={`h-3.5 w-3.5 ${
                sseConnected ? "animate-pulse text-emerald-500" : "text-amber-500"
              }`}
            />
            {sseConnected
              ? "Live • SSE Connected"
              : "Reconnecting • Polling 5s"}
          </div>

          <button
            type="button"
            onClick={() => fetchDashboard()}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 shadow-sm transition hover:bg-slate-50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </button>
        </div>
      </div>

      {lastEventLabel && (
        <div className="rounded-lg border border-brand-100 bg-brand-50/70 px-3.5 py-2 text-xs font-medium text-brand-700">
          Last live update: {lastEventLabel}
        </div>
      )}

      {error && (
        <div className="flex items-start gap-3 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
          <AlertCircle className="mt-0.5 h-5 w-5 shrink-0 text-rose-600" />
          <div>{error}</div>
        </div>
      )}

      {/* Summary KPI cards */}
      {data && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
          <KpiCard
            label="Active Providers"
            value={`${data.summary.activeProviders} / ${data.summary.totalProviders}`}
            tone="slate"
          />
          <KpiCard
            label="Leads Allocated"
            value={String(data.summary.totalLeadsReceived)}
            sub={`of ${data.summary.totalMonthlyCapacity} capacity`}
            tone="indigo"
          />
          <KpiCard
            label="Remaining Quota"
            value={String(data.summary.totalRemainingQuota)}
            tone="emerald"
          />
          <KpiCard
            label="Pending Allocations"
            value={String(data.summary.pendingAllocations)}
            tone={data.summary.pendingAllocations > 0 ? "amber" : "slate"}
          />
          <KpiCard
            label="Failed Notifications"
            value={String(data.summary.failedNotifications)}
            tone={data.summary.failedNotifications > 0 ? "rose" : "slate"}
          />
        </div>
      )}

      {/* Global Search + Filter Bar */}
      <div className="flex flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:flex-row sm:items-center sm:justify-between">
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            placeholder="Search leads by customer name, mobile number, or city..."
            className="w-full rounded-xl border border-slate-300 py-2 pl-9 pr-3 text-sm outline-none transition focus:border-brand-500 focus:ring-2 focus:ring-brand-200"
          />
        </div>

        <div className="flex items-center gap-3">
          <select
            value={serviceFilter}
            onChange={(e) => {
              setServiceFilter(e.target.value);
              setPage(0);
            }}
            className="rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 outline-none focus:border-brand-500 focus:ring-2 focus:ring-brand-200"
          >
            <option value="">All Services</option>
            <option value="SERVICE_1">Service 1</option>
            <option value="SERVICE_2">Service 2</option>
            <option value="SERVICE_3">Service 3</option>
          </select>

          <div className="flex items-center gap-1 rounded-xl border border-slate-200 bg-slate-50 px-2 py-1 text-xs font-medium text-slate-600">
            <button
              type="button"
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              disabled={page <= 0}
              className="rounded p-1 hover:bg-slate-200 disabled:opacity-30"
              aria-label="Previous page"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>
            <span className="px-1 tabular-nums">
              Page {page + 1} / {maxTotalPages}
            </span>
            <button
              type="button"
              onClick={() => setPage((p) => Math.min(maxTotalPages - 1, p + 1))}
              disabled={page + 1 >= maxTotalPages}
              className="rounded p-1 hover:bg-slate-200 disabled:opacity-30"
              aria-label="Next page"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
        </div>
      </div>

      {/* Loading State */}
      {loading && !data && (
        <div className="grid gap-6 lg:grid-cols-2">
          {[1, 2, 3, 4].map((i) => (
            <div
              key={i}
              className="h-64 animate-pulse rounded-2xl border border-slate-200 bg-white p-6"
            />
          ))}
        </div>
      )}

      {/* Provider Cards */}
      {data && (
        <div className="grid gap-6">
          {data.providers.map((provider) => (
            <ProviderCard
              key={provider.id}
              provider={provider}
              localSearch={providerSearches[provider.id] ?? ""}
              onLocalSearchChange={(val) =>
                setProviderSearches((prev) => ({
                  ...prev,
                  [provider.id]: val,
                }))
              }
            />
          ))}
        </div>
      )}
    </div>
  );
}

function KpiCard({
  label,
  value,
  sub,
  tone,
}: {
  label: string;
  value: string;
  sub?: string;
  tone: "slate" | "indigo" | "emerald" | "amber" | "rose";
}) {
  const accent: Record<typeof tone, string> = {
    slate: "text-slate-900",
    indigo: "text-brand-700",
    emerald: "text-emerald-700",
    amber: "text-amber-700",
    rose: "text-rose-700",
  };
  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
      <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
        {label}
      </p>
      <p className={`mt-1.5 text-2xl font-bold tabular-nums ${accent[tone]}`}>
        {value}
      </p>
      {sub && <p className="mt-0.5 text-xs text-slate-500">{sub}</p>}
    </div>
  );
}

function ProviderCard({
  provider,
  localSearch,
  onLocalSearchChange,
}: {
  provider: ProviderDashboardDto;
  localSearch: string;
  onLocalSearchChange: (val: string) => void;
}) {
  const pct =
    provider.monthlyQuota > 0
      ? Math.min(100, Math.round((provider.leadsReceived / provider.monthlyQuota) * 100))
      : 0;
  const barColor =
    pct >= 100
      ? "bg-rose-500"
      : pct >= 80
        ? "bg-amber-500"
        : "bg-brand-600";

  const trimmed = localSearch.trim().toLowerCase();
  const visibleLeads = trimmed
    ? provider.leads.filter(
        (l) =>
          l.customerName.toLowerCase().includes(trimmed) ||
          l.mobileNumber.includes(trimmed) ||
          l.city.toLowerCase().includes(trimmed)
      )
    : provider.leads;

  return (
    <section
      className={`overflow-hidden rounded-2xl border bg-white shadow-sm transition ${
        provider.active ? "border-slate-200" : "border-slate-300 bg-slate-50/70"
      }`}
    >
      {/* Top Card Header */}
      <div className="flex flex-col gap-4 border-b border-slate-100 p-5 lg:flex-row lg:items-center lg:justify-between">
        <div className="space-y-1.5">
          <div className="flex flex-wrap items-center gap-2">
            <Users className="h-4 w-4 text-slate-400" />
            <h2 className="text-lg font-bold text-slate-900">
              {provider.name}
            </h2>
            <StatusBadge
              label={provider.active ? "Active" : "Inactive"}
              tone={provider.active ? "emerald" : "rose"}
              dot
            />
            <StatusBadge
              label={`Sub: ${provider.subscriptionStatus}`}
              tone={
                provider.subscriptionStatus === "ACTIVE"
                  ? "indigo"
                  : provider.subscriptionStatus === "PENDING"
                    ? "amber"
                    : "rose"
              }
            />
          </div>

          <div className="flex flex-wrap items-center gap-2 text-xs text-slate-500">
            <span>Services:</span>
            {provider.servicesOffered.map((svc) => (
              <span
                key={svc}
                className="rounded-md bg-slate-100 px-2 py-0.5 font-medium text-slate-700"
              >
                {svc}
              </span>
            ))}
          </div>
        </div>

        {/* Quota Stats */}
        <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:gap-6">
          <div className="grid grid-cols-3 gap-4 text-center sm:text-right">
            <div>
              <span className="block text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Quota
              </span>
              <span className="text-base font-bold tabular-nums text-slate-900">
                {provider.monthlyQuota}
              </span>
            </div>
            <div>
              <span className="block text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Received
              </span>
              <span className="text-base font-bold tabular-nums text-brand-700">
                {provider.leadsReceived}
              </span>
            </div>
            <div>
              <span className="block text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                Remaining
              </span>
              <span
                className={`text-base font-bold tabular-nums ${
                  provider.remainingQuota === 0
                    ? "text-rose-600"
                    : "text-emerald-700"
                }`}
              >
                {provider.remainingQuota}
              </span>
            </div>
          </div>

          <div className="w-full sm:w-36">
            <div className="flex items-center justify-between text-[11px] font-medium text-slate-500">
              <span>Utilization</span>
              <span className="tabular-nums">{pct}%</span>
            </div>
            <div className="mt-1 h-2 overflow-hidden rounded-full bg-slate-200">
              <div
                className={`h-full rounded-full transition-all duration-300 ${barColor}`}
                style={{ width: `${pct}%` }}
              />
            </div>
          </div>
        </div>
      </div>

      {/* Per-provider mini search + lead count */}
      <div className="flex flex-wrap items-center justify-between gap-2 bg-slate-50/60 px-5 py-2.5 text-xs text-slate-600">
        <span>
          Showing{" "}
          <strong className="font-semibold text-slate-800">
            {visibleLeads.length}
          </strong>{" "}
          of{" "}
          <strong className="font-semibold text-slate-800">
            {provider.totalMatchingLeads}
          </strong>{" "}
          matching lead{provider.totalMatchingLeads === 1 ? "" : "s"}
        </span>
        {provider.leads.length > 0 && (
          <input
            type="text"
            value={localSearch}
            onChange={(e) => onLocalSearchChange(e.target.value)}
            placeholder={`Filter ${provider.name} leads...`}
            className="w-52 rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs outline-none focus:border-brand-400 focus:ring-1 focus:ring-brand-200"
          />
        )}
      </div>

      {/* Leads Table */}
      {visibleLeads.length === 0 ? (
        <div className="px-5 py-8 text-center text-sm text-slate-400">
          No leads assigned matching the current filters.
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full min-w-[780px] text-left text-sm">
            <thead className="border-y border-slate-100 bg-slate-50 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
              <tr>
                <th className="px-5 py-2.5">Customer</th>
                <th className="px-4 py-2.5">Mobile</th>
                <th className="px-4 py-2.5">City</th>
                <th className="px-4 py-2.5">Service</th>
                <th className="px-4 py-2.5">Description</th>
                <th className="px-4 py-2.5">Received</th>
                <th className="px-5 py-2.5 text-right">Notification</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {visibleLeads.map((lead) => (
                <tr key={lead.assignmentId} className="hover:bg-slate-50/70">
                  <td className="px-5 py-3">
                    <div className="font-semibold text-slate-900">
                      {lead.customerName}
                    </div>
                    <span className="text-[11px] font-medium text-slate-400">
                      Lead #{lead.leadId} ·{" "}
                      {lead.isMandatory ? "Mandatory" : "Round-Robin"}
                    </span>
                  </td>
                  <td className="px-4 py-3 tabular-nums text-slate-700">
                    {lead.mobileNumber}
                  </td>
                  <td className="px-4 py-3 text-slate-700">{lead.city}</td>
                  <td className="px-4 py-3">
                    <StatusBadge label={lead.serviceName} tone="indigo" />
                  </td>
                  <td className="max-w-xs px-4 py-3 text-xs text-slate-600">
                    <p className="line-clamp-2">{lead.description}</p>
                  </td>
                  <td className="whitespace-nowrap px-4 py-3 text-xs text-slate-500">
                    {formatDate(lead.assignedAt)}
                  </td>
                  <td className="px-5 py-3 text-right">
                    <StatusBadge
                      label={lead.notificationStatus}
                      tone={
                        lead.notificationStatus === "SENT"
                          ? "emerald"
                          : lead.notificationStatus === "FAILED"
                            ? "rose"
                            : "amber"
                      }
                      dot
                    />
                    {lead.retryCount > 0 && (
                      <div className="mt-0.5 text-[10px] text-slate-400">
                        Retries: {lead.retryCount}
                      </div>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
