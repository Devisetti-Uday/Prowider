"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import {
  AlertCircle,
  AlertTriangle,
  ArrowRight,
  CheckCircle2,
  Clock,
  Loader2,
  Mail,
  Send,
} from "lucide-react";
import { api, ApiError } from "@/lib/api";
import type { LeadResponse, ServiceDto } from "@/lib/types";
import { StatusBadge } from "@/components/StatusBadge";

const SERVICE_HINTS: Record<string, string> = {
  SERVICE_1: "Mandatory: Provider 1 • Round-Robin Pool: Providers 2, 3, 4 (pick 2)",
  SERVICE_2: "Mandatory: Provider 5 • Round-Robin Pool: Providers 6, 7, 8 (pick 2)",
  SERVICE_3:
    "Mandatory: Provider 1 & 4 • Round-Robin Pool: Providers 2, 3, 5, 6, 7, 8 (pick 1)",
};

export default function RequestServicePage() {
  const [services, setServices] = useState<ServiceDto[]>([]);
  const [servicesError, setServicesError] = useState<string | null>(null);

  const [customerName, setCustomerName] = useState("");
  const [mobileNumber, setMobileNumber] = useState("");
  const [city, setCity] = useState("");
  const [serviceCode, setServiceCode] = useState(""); // Intentionally NO default selected
  const [description, setDescription] = useState("");

  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [submitError, setSubmitError] = useState<{
    message: string;
    isDuplicate: boolean;
  } | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState<LeadResponse | null>(null);

  useEffect(() => {
    api
      .getServices()
      .then((data) => setServices(data))
      .catch((err: Error) =>
        setServicesError(
          err.message || "Unable to load services from backend API."
        )
      );
  }, []);

  function validateClient(): Record<string, string> {
    const errs: Record<string, string> = {};
    if (customerName.trim().length < 2) {
      errs.customerName = "Please enter your full name (at least 2 characters).";
    }
    if (!/^[0-9]{10}$/.test(mobileNumber.trim())) {
      errs.mobileNumber = "Mobile number must be exactly 10 digits.";
    }
    if (city.trim().length < 2) {
      errs.city = "Please enter your city.";
    }
    if (!serviceCode) {
      errs.serviceCode = "Please select a service type.";
    }
    if (description.trim().length < 5) {
      errs.description = "Please describe your requirement (at least 5 characters).";
    }
    return errs;
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setSubmitError(null);
    setResult(null);

    const clientErrs = validateClient();
    setFieldErrors(clientErrs);
    if (Object.keys(clientErrs).length > 0) {
      return;
    }

    setSubmitting(true);
    try {
      const response = await api.submitLead({
        customerName: customerName.trim(),
        mobileNumber: mobileNumber.trim(),
        city: city.trim(),
        serviceCode,
        description: description.trim(),
      });
      setResult(response);
      // Clear form except keep easy repeat testing
      setCustomerName("");
      setMobileNumber("");
      setCity("");
      setServiceCode("");
      setDescription("");
      setFieldErrors({});
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.fieldErrors) {
          setFieldErrors(err.fieldErrors);
        }
        setSubmitError({
          message: err.message,
          isDuplicate: err.status === 409,
        });
      } else {
        setSubmitError({
          message: "Failed to submit enquiry. Please verify the backend is running.",
          isDuplicate: false,
        });
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900">
          Request a Service
        </h1>
        <p className="mt-1.5 text-sm text-slate-600">
          Submit your requirement below. Prowider automatically assigns your
          enquiry to{" "}
          <strong className="font-semibold text-slate-900">
            3 distinct providers
          </strong>{" "}
          in a single atomic database transaction.
        </p>
      </div>

      {servicesError && (
        <div className="flex items-start gap-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800">
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
          <div>
            <p className="font-semibold">Could not reach the backend API</p>
            <p className="mt-0.5">{servicesError}</p>
          </div>
        </div>
      )}

      {submitError && (
        <div
          role="alert"
          className={`flex items-start gap-3 rounded-xl border p-4 text-sm ${
            submitError.isDuplicate
              ? "border-amber-300 bg-amber-50 text-amber-900"
              : "border-rose-200 bg-rose-50 text-rose-800"
          }`}
        >
          {submitError.isDuplicate ? (
            <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
          ) : (
            <AlertCircle className="mt-0.5 h-5 w-5 shrink-0 text-rose-600" />
          )}
          <div>
            <p className="font-semibold">
              {submitError.isDuplicate
                ? "Duplicate Enquiry Rejected (409 Conflict)"
                : "Submission Error"}
            </p>
            <p className="mt-0.5">{submitError.message}</p>
          </div>
        </div>
      )}

      {result && (
        <div
          className={`rounded-2xl border p-6 shadow-sm ${
            result.allocationStatus === "ALLOCATED"
              ? "border-emerald-200 bg-emerald-50/60"
              : "border-amber-200 bg-amber-50/70"
          }`}
        >
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2.5">
              {result.allocationStatus === "ALLOCATED" ? (
                <CheckCircle2 className="h-6 w-6 text-emerald-600" />
              ) : (
                <Clock className="h-6 w-6 text-amber-600" />
              )}
              <div>
                <h2 className="text-base font-bold text-slate-900">
                  Lead #{result.id}{" "}
                  {result.allocationStatus === "ALLOCATED"
                    ? "Allocated Successfully"
                    : "Saved as Pending Allocation"}
                </h2>
                <p className="text-xs text-slate-600">
                  {result.customerName} · {result.mobileNumber} · {result.city} ·{" "}
                  {result.serviceName}
                </p>
              </div>
            </div>
            <StatusBadge
              label={result.allocationStatus}
              tone={result.allocationStatus === "ALLOCATED" ? "emerald" : "amber"}
              dot
            />
          </div>

          {result.allocationStatus === "ALLOCATED" ? (
            <div className="mt-4">
              <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                Assigned Providers ({result.assignments.length})
              </p>
              <div className="mt-2 grid gap-2.5 sm:grid-cols-3">
                {result.assignments.map((a) => (
                  <div
                    key={a.assignmentId}
                    className="rounded-xl border border-emerald-200/80 bg-white p-3 shadow-sm"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-semibold text-slate-900">
                        {a.providerName}
                      </span>
                      <StatusBadge
                        label={a.isMandatory ? "Mandatory" : "Round-Robin"}
                        tone={a.isMandatory ? "indigo" : "slate"}
                      />
                    </div>
                    <div className="mt-2 flex items-center gap-1.5 text-xs">
                      <Mail className="h-3.5 w-3.5 text-slate-400" />
                      <StatusBadge
                        label={`Email: ${a.notificationStatus}`}
                        tone={
                          a.notificationStatus === "SENT"
                            ? "emerald"
                            : a.notificationStatus === "FAILED"
                              ? "rose"
                              : "amber"
                        }
                      />
                    </div>
                    {a.notificationError && (
                      <p className="mt-1.5 text-[11px] text-rose-600">
                        {a.notificationError}
                      </p>
                    )}
                  </div>
                ))}
              </div>
            </div>
          ) : (
            <div className="mt-3 rounded-xl border border-amber-200 bg-white p-3 text-sm text-amber-900">
              <span className="font-semibold">Reason: </span>
              {result.pendingReason}
            </div>
          )}

          <div className="mt-4 flex flex-wrap gap-3">
            <Link
              href="/dashboard"
              className="inline-flex items-center gap-1.5 text-xs font-semibold text-brand-700 hover:underline"
            >
              View live update on Provider Dashboard
              <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
        </div>
      )}

      {/* Enquiry Form */}
      <form
        onSubmit={handleSubmit}
        noValidate
        className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8"
      >
        <div className="grid gap-5 sm:grid-cols-2">
          <div>
            <label
              htmlFor="customerName"
              className="block text-sm font-semibold text-slate-700"
            >
              Customer Name <span className="text-rose-500">*</span>
            </label>
            <input
              id="customerName"
              type="text"
              value={customerName}
              onChange={(e) => setCustomerName(e.target.value)}
              placeholder="e.g., Aarav Sharma"
              className={`mt-1.5 w-full rounded-xl border px-3.5 py-2.5 text-sm shadow-sm outline-none transition focus:ring-2 ${
                fieldErrors.customerName
                  ? "border-rose-400 focus:border-rose-500 focus:ring-rose-200"
                  : "border-slate-300 focus:border-brand-500 focus:ring-brand-200"
              }`}
            />
            {fieldErrors.customerName && (
              <p className="mt-1 text-xs font-medium text-rose-600">
                {fieldErrors.customerName}
              </p>
            )}
          </div>

          <div>
            <label
              htmlFor="mobileNumber"
              className="block text-sm font-semibold text-slate-700"
            >
              Mobile Number (10 digits) <span className="text-rose-500">*</span>
            </label>
            <input
              id="mobileNumber"
              type="tel"
              inputMode="numeric"
              maxLength={10}
              value={mobileNumber}
              onChange={(e) =>
                setMobileNumber(e.target.value.replace(/\D/g, "").slice(0, 10))
              }
              placeholder="9876543210"
              className={`mt-1.5 w-full rounded-xl border px-3.5 py-2.5 text-sm tabular-nums shadow-sm outline-none transition focus:ring-2 ${
                fieldErrors.mobileNumber
                  ? "border-rose-400 focus:border-rose-500 focus:ring-rose-200"
                  : "border-slate-300 focus:border-brand-500 focus:ring-brand-200"
              }`}
            />
            {fieldErrors.mobileNumber && (
              <p className="mt-1 text-xs font-medium text-rose-600">
                {fieldErrors.mobileNumber}
              </p>
            )}
          </div>
        </div>

        <div className="grid gap-5 sm:grid-cols-2">
          <div>
            <label
              htmlFor="city"
              className="block text-sm font-semibold text-slate-700"
            >
              City <span className="text-rose-500">*</span>
            </label>
            <input
              id="city"
              type="text"
              value={city}
              onChange={(e) => setCity(e.target.value)}
              placeholder="e.g., Bengaluru"
              className={`mt-1.5 w-full rounded-xl border px-3.5 py-2.5 text-sm shadow-sm outline-none transition focus:ring-2 ${
                fieldErrors.city
                  ? "border-rose-400 focus:border-rose-500 focus:ring-rose-200"
                  : "border-slate-300 focus:border-brand-500 focus:ring-brand-200"
              }`}
            />
            {fieldErrors.city && (
              <p className="mt-1 text-xs font-medium text-rose-600">
                {fieldErrors.city}
              </p>
            )}
          </div>

          <div>
            <label
              htmlFor="serviceCode"
              className="block text-sm font-semibold text-slate-700"
            >
              Service Type <span className="text-rose-500">*</span>
            </label>
            <select
              id="serviceCode"
              value={serviceCode}
              onChange={(e) => setServiceCode(e.target.value)}
              className={`mt-1.5 w-full rounded-xl border bg-white px-3.5 py-2.5 text-sm shadow-sm outline-none transition focus:ring-2 ${
                fieldErrors.serviceCode
                  ? "border-rose-400 focus:border-rose-500 focus:ring-rose-200"
                  : "border-slate-300 focus:border-brand-500 focus:ring-brand-200"
              }`}
            >
              <option value="">-- Select a service --</option>
              {services.length > 0 ? (
                services.map((s) => (
                  <option key={s.code} value={s.code}>
                    {s.name}
                  </option>
                ))
              ) : (
                <>
                  <option value="SERVICE_1">Service 1</option>
                  <option value="SERVICE_2">Service 2</option>
                  <option value="SERVICE_3">Service 3</option>
                </>
              )}
            </select>
            {fieldErrors.serviceCode && (
              <p className="mt-1 text-xs font-medium text-rose-600">
                {fieldErrors.serviceCode}
              </p>
            )}
            {serviceCode && SERVICE_HINTS[serviceCode] && (
              <p className="mt-1 text-[11px] font-medium text-slate-500">
                {SERVICE_HINTS[serviceCode]}
              </p>
            )}
          </div>
        </div>

        <div>
          <label
            htmlFor="description"
            className="block text-sm font-semibold text-slate-700"
          >
            Description of Requirement <span className="text-rose-500">*</span>
          </label>
          <textarea
            id="description"
            rows={4}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            placeholder="Describe your requirement, preferred timeline, and any specific details..."
            className={`mt-1.5 w-full rounded-xl border px-3.5 py-2.5 text-sm shadow-sm outline-none transition focus:ring-2 ${
              fieldErrors.description
                ? "border-rose-400 focus:border-rose-500 focus:ring-rose-200"
                : "border-slate-300 focus:border-brand-500 focus:ring-brand-200"
            }`}
          />
          {fieldErrors.description && (
            <p className="mt-1 text-xs font-medium text-rose-600">
              {fieldErrors.description}
            </p>
          )}
        </div>

        <div className="flex flex-col items-stretch justify-between gap-3 border-t border-slate-100 pt-4 sm:flex-row sm:items-center">
          <p className="text-xs text-slate-500">
            Same mobile + same service is rejected (409). Same mobile + different
            service is allowed.
          </p>
          <button
            type="submit"
            disabled={submitting}
            className="inline-flex items-center justify-center gap-2 rounded-xl bg-brand-600 px-6 py-2.5 text-sm font-semibold text-white shadow-sm shadow-brand-600/20 transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
          >
            {submitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                Allocating...
              </>
            ) : (
              <>
                <Send className="h-4 w-4" />
                Submit Enquiry
              </>
            )}
          </button>
        </div>
      </form>
    </div>
  );
}
