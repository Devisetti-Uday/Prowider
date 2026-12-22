import type {
  BatchTestResult,
  DashboardResponse,
  FailedNotificationDto,
  LeadResponse,
  NotificationConfigDto,
  PaymentEventsResponse,
  ServiceDto,
  WebhookSimulateResult,
} from "./types";

export const API_BASE_URL =
  process.env.NEXT_PUBLIC_API_URL?.replace(/\/$/, "") ||
  "http://localhost:8080";

export class ApiError extends Error {
  status: number;
  code?: string;
  fieldErrors?: Record<string, string>;

  constructor(
    message: string,
    status: number,
    code?: string,
    fieldErrors?: Record<string, string>
  ) {
    super(message);
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  adminKey?: string
): Promise<T> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    ...(options.headers as Record<string, string> | undefined),
  };
  if (adminKey) {
    headers["X-Admin-Key"] = adminKey;
  }

  const res = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers,
    cache: "no-store",
  });

  const text = await res.text();
  let data: unknown = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = text;
    }
  }

  if (!res.ok) {
    const errObj = (data && typeof data === "object" ? data : {}) as Record<
      string,
      unknown
    >;
    throw new ApiError(
      (errObj.message as string) || `Request failed with status ${res.status}`,
      res.status,
      errObj.error as string | undefined,
      errObj.fieldErrors as Record<string, string> | undefined
    );
  }

  return data as T;
}

export const api = {
  getServices: () => request<ServiceDto[]>("/api/services"),

  submitLead: (payload: {
    customerName: string;
    mobileNumber: string;
    city: string;
    serviceCode: string;
    description: string;
  }) =>
    request<LeadResponse>("/api/leads", {
      method: "POST",
      body: JSON.stringify(payload),
    }),

  getDashboard: (params: {
    search?: string;
    serviceCode?: string;
    page?: number;
    size?: number;
  }) => {
    const qs = new URLSearchParams();
    if (params.search) qs.set("search", params.search);
    if (params.serviceCode) qs.set("serviceCode", params.serviceCode);
    qs.set("page", String(params.page ?? 0));
    qs.set("size", String(params.size ?? 10));
    return request<DashboardResponse>(`/api/dashboard?${qs.toString()}`);
  },

  verifyAdminKey: (adminKey: string) =>
    request<{ authenticated: boolean; message: string }>(
      "/api/test/auth/verify",
      {},
      adminKey
    ),

  generateSingleLead: (adminKey: string, serviceCode?: string) => {
    const qs = serviceCode ? `?serviceCode=${encodeURIComponent(serviceCode)}` : "";
    return request<LeadResponse>(
      `/api/test/leads/single${qs}`,
      { method: "POST" },
      adminKey
    );
  },

  generateBatchLeads: (
    adminKey: string,
    count: number,
    serviceCode?: string
  ) => {
    const qs = new URLSearchParams({ count: String(count) });
    if (serviceCode) qs.set("serviceCode", serviceCode);
    return request<BatchTestResult>(
      `/api/test/leads/batch?${qs.toString()}`,
      { method: "POST" },
      adminKey
    );
  },

  simulateWebhook: (
    adminKey: string,
    payload: {
      providerId: number;
      scenario:
        | "payment-success"
        | "payment-failed"
        | "duplicate-webhook"
        | "invalid-signature";
    }
  ) =>
    request<WebhookSimulateResult>(
      "/api/test/webhook/simulate",
      {
        method: "POST",
        body: JSON.stringify(payload),
      },
      adminKey
    ),

  getNotificationConfig: (adminKey: string) =>
    request<NotificationConfigDto>("/api/test/notification-config", {}, adminKey),

  updateNotificationConfig: (
    adminKey: string,
    config: NotificationConfigDto
  ) =>
    request<NotificationConfigDto>(
      "/api/test/notification-config",
      {
        method: "POST",
        body: JSON.stringify(config),
      },
      adminKey
    ),

  getPendingLeads: (adminKey: string) =>
    request<LeadResponse[]>("/api/leads/pending", {}, adminKey),

  retryPendingLead: (adminKey: string, leadId: number) =>
    request<LeadResponse>(
      `/api/leads/pending/${leadId}/retry`,
      { method: "POST" },
      adminKey
    ),

  getFailedNotifications: (adminKey: string) =>
    request<FailedNotificationDto[]>(
      "/api/notifications/failed",
      {},
      adminKey
    ),

  retryNotification: (adminKey: string, assignmentId: number) =>
    request<FailedNotificationDto>(
      `/api/notifications/${assignmentId}/retry`,
      { method: "POST" },
      adminKey
    ),

  toggleProviderActive: (adminKey: string, providerId: number) =>
    request<Record<string, unknown>>(
      `/api/providers/${providerId}/toggle-active`,
      { method: "PATCH" },
      adminKey
    ),

  getPaymentEvents: (adminKey: string) =>
    request<PaymentEventsResponse>("/api/payments/events", {}, adminKey),
};
