"use client";

import React, { useCallback, useEffect, useState } from "react";
import {
  AlertCircle,
  CheckCircle2,
  KeyRound,
  Loader2,
  Lock,
  MailWarning,
  RefreshCw,
  RotateCcw,
  ShieldAlert,
  ShieldCheck,
  Zap,
} from "lucide-react";
import { api, ApiError } from "@/lib/api";
import type {
  FailedNotificationDto,
  LeadResponse,
  NotificationConfigDto,
  PaymentEventsResponse,
  ProviderDashboardDto,
} from "@/lib/types";
import { StatusBadge } from "@/components/StatusBadge";

const STORAGE_KEY = "prowider_admin_key";

interface LogEntry {
  id: string;
  time: string;
  title: string;
  tone: "emerald" | "amber" | "rose" | "indigo";
  summary: string;
  payload: unknown;
}

export default function TestToolsPage() {
  const [adminKey, setAdminKey] = useState<string | null>(null);
  const [keyInput, setKeyInput] = useState("");
  const [authError, setAuthError] = useState<string | null>(null);
  const [verifying, setVerifying] = useState(false);

  const [providers, setProviders] = useState<ProviderDashboardDto[]>([]);
  const [pendingLeads, setPendingLeads] = useState<LeadResponse[]>([]);
  const [failedNotifications, setFailedNotifications] = useState<
    FailedNotificationDto[]
  >([]);
  const [notifConfig, setNotifConfig] = useState<NotificationConfigDto>({
    failNextLead: false,
    failureRatePercent: 0,
  });
  const [paymentEvents, setPaymentEvents] =
    useState<PaymentEventsResponse | null>(null);

  const [batchService, setBatchService] = useState("");
  const [selectedProviderId, setSelectedProviderId] = useState<number>(1);
  const [busyAction, setBusyAction] = useState<string | null>(null);
  const [logs, setLogs] = useState<LogEntry[]>([]);

  const addLog = useCallback(
    (
      title: string,
      tone: LogEntry["tone"],
      summary: string,
      payload: unknown
    ) => {
      setLogs((prev) => [
        {
          id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
          time: new Date().toLocaleTimeString(),
          title,
          tone,
          summary,
          payload,
        },
        ...prev.slice(0, 14),
      ]);
    },
    []
  );

  const loadAll = useCallback(async (key: string) => {
    try {
      const [dash, pending, failed, cfg, pay] = await Promise.all([
        api.getDashboard({ page: 0, size: 1 }),
        api.getPendingLeads(key),
        api.getFailedNotifications(key),
        api.getNotificationConfig(key),
        api.getPaymentEvents(key),
      ]);
      setProviders(dash.providers);
      if (dash.providers.length > 0) {
        setSelectedProviderId((prev) =>
          dash.providers.some((p) => p.id === prev) ? prev : dash.providers[0].id
        );
      }
      setPendingLeads(pending);
      setFailedNotifications(failed);
      setNotifConfig(cfg);
      setPaymentEvents(pay);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        sessionStorage.removeItem(STORAGE_KEY);
        setAdminKey(null);
        setAuthError("Session key expired or invalid. Please unlock again.");
      }
    }
  }, []);

  // Restore sessionStorage key on mount
  useEffect(() => {
    const saved = sessionStorage.getItem(STORAGE_KEY);
    if (!saved) return;
    api
      .verifyAdminKey(saved)
      .then(() => {
        setAdminKey(saved);
        loadAll(saved);
      })
      .catch(() => {
        sessionStorage.removeItem(STORAGE_KEY);
      });
  }, [loadAll]);

  async function handleUnlock(e: React.FormEvent) {
    e.preventDefault();
    setAuthError(null);
    const trimmed = keyInput.trim();
    if (!trimmed) {
      setAuthError("Please enter the ADMIN_TEST_KEY.");
      return;
    }
    setVerifying(true);
    try {
      await api.verifyAdminKey(trimmed);
      sessionStorage.setItem(STORAGE_KEY, trimmed);
      setAdminKey(trimmed);
      setKeyInput("");
      await loadAll(trimmed);
    } catch (err) {
      setAuthError(
        err instanceof ApiError
          ? err.message
          : "Unable to verify key with backend API."
      );
    } finally {
      setVerifying(false);
    }
  }

  function handleLock() {
    sessionStorage.removeItem(STORAGE_KEY);
    setAdminKey(null);
    setLogs([]);
  }

  async function runAction(actionId: string, fn: (key: string) => Promise<void>) {
    if (!adminKey) return;
    setBusyAction(actionId);
    try {
      await fn(adminKey);
      await loadAll(adminKey);
    } catch (err) {
      const msg =
        err instanceof Error ? err.message : "Operation failed unexpectedly.";
      addLog("Operation Error", "rose", msg, { error: msg });
    } finally {
      setBusyAction(null);
    }
  }

  // Unlock Gate View
  if (!adminKey) {
    return (
      <div className="mx-auto max-w-md py-12">
        <div className="rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
          <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-brand-50 text-brand-600">
            <KeyRound className="h-6 w-6" />
          </div>
          <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">
            Protected Test Tools
          </h1>
          <p className="mt-1.5 text-sm text-slate-600">
            Enter your{" "}
            <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs font-mono text-slate-800">
              ADMIN_TEST_KEY
            </code>{" "}
            to unlock concurrency tests, webhook simulators, and retry controls.
            Stored in{" "}
            <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs font-mono text-slate-800">
              sessionStorage
            </code>{" "}
            only.
          </p>

          {authError && (
            <div className="mt-4 flex items-start gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs font-medium text-rose-700">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{authError}</span>
            </div>
          )}

          <form onSubmit={handleUnlock} className="mt-5 space-y-4">
            <div>
              <label
                htmlFor="adminKeyInput"
                className="block text-xs font-semibold uppercase tracking-wider text-slate-500"
              >
                Admin Test Key
              </label>
              <input
                id="adminKeyInput"
                type="password"
                autoComplete="off"
                value={keyInput}
                onChange={(e) => setKeyInput(e.target.value)}
                placeholder="Enter ADMIN_TEST_KEY"
                className="mt-1.5 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm outline-none focus:border-brand-500 focus:ring-2 focus:ring-brand-200"
              />
            </div>
            <button
              type="submit"
              disabled={verifying}
              className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-brand-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:opacity-60"
            >
              {verifying ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" />
                  Verifying...
                </>
              ) : (
                <>
                  <ShieldCheck className="h-4 w-4" />
                  Unlock Test Panel
                </>
              )}
            </button>
          </form>

          <p className="mt-5 text-center text-[11px] text-slate-400">
            Default local dev key is configured via{" "}
            <code className="font-mono">ADMIN_TEST_KEY</code> in{" "}
            <code className="font-mono">backend/.env.example</code>.
          </p>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div>
          <div className="flex items-center gap-2">
            <h1 className="text-3xl font-bold tracking-tight text-slate-900">
              Admin &amp; Testing Tools
            </h1>
            <StatusBadge label="Unlocked" tone="emerald" dot />
          </div>
          <p className="mt-1 text-sm text-slate-600">
            Execute concurrent load bursts, simulate HMAC-signed payment
            webhooks, toggle provider availability, and retry pending/failed
            records.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => loadAll(adminKey)}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 shadow-sm hover:bg-slate-50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh All
          </button>
          <button
            type="button"
            onClick={handleLock}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 shadow-sm hover:bg-slate-50"
          >
            <Lock className="h-3.5 w-3.5" />
            Lock Panel
          </button>
        </div>
      </div>

      {/* Top Action Grid: Lead Simulator & Webhook Simulator */}
      <div className="grid gap-6 lg:grid-cols-2">
        {/* Concurrency & Lead Generator */}
        <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-2">
            <Zap className="h-5 w-5 text-brand-600" />
            <h2 className="text-lg font-bold text-slate-900">
              Lead &amp; Concurrency Simulator
            </h2>
          </div>
          <p className="mt-1 text-xs text-slate-500">
            Uses a real thread pool + CountDownLatch barrier against PostgreSQL{" "}
            <code className="font-mono">SELECT ... FOR UPDATE</code> locks.
          </p>

          <div className="mt-4">
            <label className="block text-xs font-semibold text-slate-600">
              Target Service (optional)
            </label>
            <select
              value={batchService}
              onChange={(e) => setBatchService(e.target.value)}
              className="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm outline-none focus:border-brand-500 focus:ring-2 focus:ring-brand-200"
            >
              <option value="">Mix all services (Service 1, 2, 3)</option>
              <option value="SERVICE_1">Service 1 only</option>
              <option value="SERVICE_2">Service 2 only</option>
              <option value="SERVICE_3">Service 3 only</option>
            </select>
          </div>

          <div className="mt-4 grid gap-2.5 sm:grid-cols-3">
            <button
              type="button"
              disabled={busyAction !== null}
              onClick={() =>
                runAction("single", async (key) => {
                  const res = await api.generateSingleLead(
                    key,
                    batchService || undefined
                  );
                  addLog(
                    `Single Lead #${res.id}`,
                    res.allocationStatus === "ALLOCATED" ? "emerald" : "amber",
                    res.allocationStatus === "ALLOCATED"
                      ? `Allocated to ${res.assignments
                          .map((a) => a.providerName)
                          .join(", ")}`
                      : `PENDING_ALLOCATION: ${res.pendingReason}`,
                    res
                  );
                })
              }
              className="inline-flex items-center justify-center gap-1.5 rounded-xl border border-brand-200 bg-brand-50 px-3 py-2.5 text-xs font-semibold text-brand-700 transition hover:bg-brand-100 disabled:opacity-50"
            >
              {busyAction === "single" && (
                <Loader2 className="h-3.5 w-3.5 animate-spin" />
              )}
              Generate 1 Lead
            </button>

            <button
              type="button"
              disabled={busyAction !== null}
              onClick={() =>
                runAction("batch10", async (key) => {
                  const res = await api.generateBatchLeads(
                    key,
                    10,
                    batchService || undefined
                  );
                  addLog(
                    "Concurrent Batch (10 Leads)",
                    res.errors > 0 ? "rose" : "indigo",
                    `Allocated: ${res.allocated} · Pending: ${res.pending} · Duplicate: ${res.duplicateRejected} · Errors: ${res.errors} · ${res.durationMs}ms`,
                    res
                  );
                })
              }
              className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-brand-600 px-3 py-2.5 text-xs font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:opacity-50"
            >
              {busyAction === "batch10" && (
                <Loader2 className="h-3.5 w-3.5 animate-spin" />
              )}
              10 Simultaneous
            </button>

            <button
              type="button"
              disabled={busyAction !== null}
              onClick={() =>
                runAction("batch20", async (key) => {
                  const res = await api.generateBatchLeads(
                    key,
                    20,
                    batchService || undefined
                  );
                  addLog(
                    "Concurrent Batch (20 Leads)",
                    res.errors > 0 ? "rose" : "indigo",
                    `Allocated: ${res.allocated} · Pending: ${res.pending} · Duplicate: ${res.duplicateRejected} · Errors: ${res.errors} · ${res.durationMs}ms`,
                    res
                  );
                })
              }
              className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-slate-900 px-3 py-2.5 text-xs font-semibold text-white shadow-sm transition hover:bg-slate-800 disabled:opacity-50"
            >
              {busyAction === "batch20" && (
                <Loader2 className="h-3.5 w-3.5 animate-spin" />
              )}
              20 Simultaneous
            </button>
          </div>

          {/* Email failure simulation toggle */}
          <div className="mt-5 flex items-center justify-between rounded-xl border border-slate-200 bg-slate-50 p-3.5">
            <div className="flex items-start gap-2.5">
              <MailWarning className="mt-0.5 h-4 w-4 text-amber-600" />
              <div>
                <p className="text-xs font-semibold text-slate-800">
                  Simulate Email Failure on Next Lead
                </p>
                <p className="text-[11px] text-slate-500">
                  Next allocated lead saves all 3 assignments with{" "}
                  <code className="font-mono">FAILED</code> status for retry
                  testing.
                </p>
              </div>
            </div>
            <button
              type="button"
              disabled={busyAction !== null}
              onClick={() =>
                runAction("toggleFailNext", async (key) => {
                  const updated = await api.updateNotificationConfig(key, {
                    failNextLead: !notifConfig.failNextLead,
                    failureRatePercent: notifConfig.failureRatePercent,
                  });
                  setNotifConfig(updated);
                  addLog(
                    "Email Failure Toggle",
                    updated.failNextLead ? "amber" : "emerald",
                    updated.failNextLead
                      ? "Next lead's 3 email notifications will simulate failure."
                      : "Email failure simulation turned OFF.",
                    updated
                  );
                })
              }
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
                notifConfig.failNextLead
                  ? "bg-amber-600 text-white hover:bg-amber-700"
                  : "border border-slate-300 bg-white text-slate-700 hover:bg-slate-100"
              }`}
            >
              {notifConfig.failNextLead ? "ON (Armed)" : "OFF"}
            </button>
          </div>
        </section>

        {/* Subscription & Webhook Simulator */}
        <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-2">
            <ShieldAlert className="h-5 w-5 text-emerald-600" />
            <h2 className="text-lg font-bold text-slate-900">
              Subscription &amp; Webhook Simulator
            </h2>
          </div>
          <p className="mt-1 text-xs text-slate-500">
            Exercises real HMAC-SHA256 signing, constant-time verification,
            idempotency, and audit logging.
          </p>

          <div className="mt-4">
            <label className="block text-xs font-semibold text-slate-600">
              Select Provider
            </label>
            <select
              value={selectedProviderId}
              onChange={(e) => setSelectedProviderId(Number(e.target.value))}
              className="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm outline-none focus:border-brand-500 focus:ring-2 focus:ring-brand-200"
            >
              {providers.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name} — {p.leadsReceived}/{p.monthlyQuota} used (
                  {p.remainingQuota} left)
                </option>
              ))}
            </select>
          </div>

          <div className="mt-4 grid gap-2.5 sm:grid-cols-2">
            {(
              [
                {
                  scenario: "payment-success",
                  label: "Successful Payment",
                  cls: "bg-emerald-600 text-white hover:bg-emerald-700",
                  tone: "emerald" as const,
                },
                {
                  scenario: "payment-failed",
                  label: "Failed Payment",
                  cls: "border border-amber-300 bg-amber-50 text-amber-900 hover:bg-amber-100",
                  tone: "amber" as const,
                },
                {
                  scenario: "duplicate-webhook",
                  label: "Duplicate Webhook Event",
                  cls: "border border-indigo-300 bg-indigo-50 text-indigo-800 hover:bg-indigo-100",
                  tone: "indigo" as const,
                },
                {
                  scenario: "invalid-signature",
                  label: "Invalid Webhook Signature",
                  cls: "border border-rose-300 bg-rose-50 text-rose-800 hover:bg-rose-100",
                  tone: "rose" as const,
                },
              ] as const
            ).map((btn) => (
              <button
                key={btn.scenario}
                type="button"
                disabled={busyAction !== null}
                onClick={() =>
                  runAction(`wh-${btn.scenario}`, async (key) => {
                    const res = await api.simulateWebhook(key, {
                      providerId: selectedProviderId,
                      scenario: btn.scenario,
                    });
                    addLog(
                      `Webhook: ${btn.label} (HTTP ${res.httpStatus})`,
                      btn.tone,
                      res.message,
                      res
                    );
                  })
                }
                className={`inline-flex items-center justify-center gap-1.5 rounded-xl px-3.5 py-2.5 text-xs font-semibold transition disabled:opacity-50 ${btn.cls}`}
              >
                {busyAction === `wh-${btn.scenario}` && (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" />
                )}
                {btn.label}
              </button>
            ))}
          </div>
        </section>
      </div>

      {/* Operation Result Log */}
      {logs.length > 0 && (
        <section className="space-y-3 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-bold text-slate-900">
              Latest Operation Results
            </h2>
            <button
              type="button"
              onClick={() => setLogs([])}
              className="text-xs font-medium text-slate-500 hover:text-slate-800"
            >
              Clear Log
            </button>
          </div>
          <div className="space-y-2.5">
            {logs.map((entry) => (
              <details
                key={entry.id}
                open={entry.id === logs[0].id}
                className="overflow-hidden rounded-xl border border-slate-200 bg-slate-50/60"
              >
                <summary className="flex cursor-pointer flex-wrap items-center justify-between gap-2 px-4 py-3 text-sm">
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge label={entry.title} tone={entry.tone} dot />
                    <span className="text-xs font-medium text-slate-700">
                      {entry.summary}
                    </span>
                  </div>
                  <span className="text-[11px] tabular-nums text-slate-400">
                    {entry.time}
                  </span>
                </summary>
                <pre className="max-h-72 overflow-auto border-t border-slate-200 bg-slate-900 p-4 text-[11px] leading-relaxed text-slate-100">
                  {JSON.stringify(entry.payload, null, 2)}
                </pre>
              </details>
            ))}
          </div>
        </section>
      )}

      {/* Provider Quotas & Active Toggle Table */}
      <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
        <div className="border-b border-slate-100 px-6 py-4">
          <h2 className="text-base font-bold text-slate-900">
            Provider Quotas &amp; Availability Controls
          </h2>
          <p className="text-xs text-slate-500">
            Toggle any provider inactive to test mandatory provider exhaustion /
            unavailability rules.
          </p>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[680px] text-left text-sm">
            <thead className="bg-slate-50 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
              <tr>
                <th className="px-6 py-2.5">Provider</th>
                <th className="px-4 py-2.5">Services</th>
                <th className="px-4 py-2.5">Quota Used</th>
                <th className="px-4 py-2.5">Remaining</th>
                <th className="px-4 py-2.5">Subscription</th>
                <th className="px-4 py-2.5">Status</th>
                <th className="px-6 py-2.5 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {providers.map((p) => (
                <tr key={p.id} className="hover:bg-slate-50/70">
                  <td className="px-6 py-3 font-semibold text-slate-900">
                    {p.name}
                  </td>
                  <td className="px-4 py-3 text-xs text-slate-600">
                    {p.servicesOffered.join(", ")}
                  </td>
                  <td className="px-4 py-3 tabular-nums font-medium text-slate-800">
                    {p.leadsReceived} / {p.monthlyQuota}
                  </td>
                  <td className="px-4 py-3 tabular-nums font-bold text-emerald-700">
                    {p.remainingQuota}
                  </td>
                  <td className="px-4 py-3">
                    <StatusBadge
                      label={p.subscriptionStatus}
                      tone={p.subscriptionStatus === "ACTIVE" ? "indigo" : "amber"}
                    />
                  </td>
                  <td className="px-4 py-3">
                    <StatusBadge
                      label={p.active ? "Active" : "Inactive"}
                      tone={p.active ? "emerald" : "rose"}
                      dot
                    />
                  </td>
                  <td className="px-6 py-3 text-right">
                    <button
                      type="button"
                      disabled={busyAction !== null}
                      onClick={() =>
                        runAction(`toggle-${p.id}`, async (key) => {
                          const res = await api.toggleProviderActive(key, p.id);
                          addLog(
                            `Toggled ${p.name}`,
                            res.active ? "emerald" : "amber",
                            `${p.name} is now ${
                              res.active ? "ACTIVE" : "INACTIVE"
                            }`,
                            res
                          );
                        })
                      }
                      className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                    >
                      {p.active ? "Set Inactive" : "Set Active"}
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      {/* Pending Leads + Failed Notifications */}
      <div className="grid gap-6 lg:grid-cols-2">
        {/* Pending Allocations */}
        <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4">
            <div>
              <h2 className="text-base font-bold text-slate-900">
                Pending Lead Allocations ({pendingLeads.length})
              </h2>
              <p className="text-xs text-slate-500">
                Leads held safely when mandatory or pool capacity was
                unavailable.
              </p>
            </div>
          </div>
          {pendingLeads.length === 0 ? (
            <div className="px-6 py-8 text-center text-xs text-slate-400">
              <CheckCircle2 className="mx-auto mb-1.5 h-5 w-5 text-emerald-400" />
              No pending lead allocations.
            </div>
          ) : (
            <ul className="divide-y divide-slate-100">
              {pendingLeads.map((lead) => (
                <li
                  key={lead.id}
                  className="flex flex-col gap-2 px-6 py-3.5 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="space-y-0.5">
                    <div className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                      <span>
                        #{lead.id} · {lead.customerName}
                      </span>
                      <StatusBadge label={lead.serviceName} tone="indigo" />
                    </div>
                    <p className="text-xs text-amber-700">
                      {lead.pendingReason}
                    </p>
                  </div>
                  <button
                    type="button"
                    disabled={busyAction !== null}
                    onClick={() =>
                      runAction(`retry-lead-${lead.id}`, async (key) => {
                        const res = await api.retryPendingLead(key, lead.id);
                        addLog(
                          `Retry Lead #${lead.id}`,
                          res.allocationStatus === "ALLOCATED"
                            ? "emerald"
                            : "amber",
                          res.allocationStatus === "ALLOCATED"
                            ? `Allocated to ${res.assignments
                                .map((a) => a.providerName)
                                .join(", ")}`
                            : `Still pending: ${res.pendingReason}`,
                          res
                        );
                      })
                    }
                    className="inline-flex shrink-0 items-center gap-1.5 rounded-lg bg-brand-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-brand-700 disabled:opacity-50"
                  >
                    <RotateCcw className="h-3.5 w-3.5" />
                    Retry Allocation
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>

        {/* Failed Notifications */}
        <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div className="border-b border-slate-100 px-6 py-4">
            <h2 className="text-base font-bold text-slate-900">
              Failed Notifications ({failedNotifications.length})
            </h2>
            <p className="text-xs text-slate-500">
              Retries only the email notification without creating duplicate
              assignments.
            </p>
          </div>
          {failedNotifications.length === 0 ? (
            <div className="px-6 py-8 text-center text-xs text-slate-400">
              <CheckCircle2 className="mx-auto mb-1.5 h-5 w-5 text-emerald-400" />
              No failed notifications.
            </div>
          ) : (
            <ul className="divide-y divide-slate-100">
              {failedNotifications.map((n) => (
                <li
                  key={n.assignmentId}
                  className="flex flex-col gap-2 px-6 py-3.5 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="space-y-0.5">
                    <div className="text-sm font-semibold text-slate-900">
                      Lead #{n.leadId} → {n.providerName}
                    </div>
                    <p className="text-xs text-rose-600">
                      {n.notificationError}
                    </p>
                    <p className="text-[11px] text-slate-400">
                      Retries: {n.retryCount} · {n.providerEmail}
                    </p>
                  </div>
                  <button
                    type="button"
                    disabled={busyAction !== null}
                    onClick={() =>
                      runAction(
                        `retry-notif-${n.assignmentId}`,
                        async (key) => {
                          const res = await api.retryNotification(
                            key,
                            n.assignmentId
                          );
                          addLog(
                            `Retry Notification #${n.assignmentId}`,
                            res.notificationStatus === "SENT"
                              ? "emerald"
                              : "rose",
                            `Status: ${res.notificationStatus} (retries: ${res.retryCount})`,
                            res
                          );
                        }
                      )
                    }
                    className="inline-flex shrink-0 items-center gap-1.5 rounded-lg border border-rose-300 bg-rose-50 px-3 py-1.5 text-xs font-semibold text-rose-800 hover:bg-rose-100 disabled:opacity-50"
                  >
                    <RotateCcw className="h-3.5 w-3.5" />
                    Retry Notification
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>

      {/* Webhook Audit Log */}
      {paymentEvents && (
        <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div className="border-b border-slate-100 px-6 py-4">
            <h2 className="text-base font-bold text-slate-900">
              Payment &amp; Webhook Event Audit Log
            </h2>
            <p className="text-xs text-slate-500">
              Recent webhook callbacks including processed, duplicate, failed,
              and rejected-signature attempts.
            </p>
          </div>
          {paymentEvents.webhookEvents.length === 0 ? (
            <div className="px-6 py-8 text-center text-xs text-slate-400">
              No webhook events recorded yet. Use the simulator above to test.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[720px] text-left text-xs">
                <thead className="bg-slate-50 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-6 py-2.5">Event ID</th>
                    <th className="px-4 py-2.5">Provider</th>
                    <th className="px-4 py-2.5">Order ID</th>
                    <th className="px-4 py-2.5">Type</th>
                    <th className="px-4 py-2.5">Signature</th>
                    <th className="px-4 py-2.5">Status</th>
                    <th className="px-6 py-2.5 text-right">Processed At</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {paymentEvents.webhookEvents.slice(0, 20).map((evt) => (
                    <tr key={evt.id} className="hover:bg-slate-50/70">
                      <td className="px-6 py-2.5 font-mono text-[11px] text-slate-800">
                        {evt.eventId}
                      </td>
                      <td className="px-4 py-2.5 text-slate-700">
                        {evt.providerName || "—"}
                      </td>
                      <td className="px-4 py-2.5 font-mono text-[11px] text-slate-600">
                        {evt.externalOrderId || "—"}
                      </td>
                      <td className="px-4 py-2.5 text-slate-600">
                        {evt.eventType}
                      </td>
                      <td className="px-4 py-2.5">
                        <StatusBadge
                          label={evt.signatureValid ? "Valid" : "Invalid"}
                          tone={evt.signatureValid ? "emerald" : "rose"}
                        />
                      </td>
                      <td className="px-4 py-2.5">
                        <StatusBadge
                          label={evt.status}
                          tone={
                            evt.status === "PROCESSED"
                              ? "emerald"
                              : evt.status === "DUPLICATE"
                                ? "indigo"
                                : evt.status === "REJECTED_SIGNATURE"
                                  ? "rose"
                                  : "amber"
                          }
                        />
                      </td>
                      <td className="px-6 py-2.5 text-right text-slate-500">
                        {new Date(evt.processedAt).toLocaleString()}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}
    </div>
  );
}
