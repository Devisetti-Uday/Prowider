export type AllocationStatus = "ALLOCATED" | "PENDING_ALLOCATION";
export type NotificationStatus = "SENT" | "FAILED" | "PENDING";
export type SubscriptionStatus = "ACTIVE" | "EXPIRED" | "PENDING";
export type PaymentStatus = "PENDING" | "SUCCESS" | "FAILED";
export type WebhookEventStatus =
  | "PROCESSED"
  | "REJECTED_SIGNATURE"
  | "DUPLICATE"
  | "FAILED";

export interface ServiceDto {
  id: number;
  code: string;
  name: string;
  rotationIndex: number;
}

export interface AssignedProviderSummary {
  assignmentId: number;
  providerId: number;
  providerName: string;
  isMandatory: boolean;
  notificationStatus: NotificationStatus;
  notificationError: string | null;
  retryCount: number;
  assignedAt: string;
}

export interface LeadResponse {
  id: number;
  customerName: string;
  mobileNumber: string;
  city: string;
  serviceCode: string;
  serviceName: string;
  description: string;
  allocationStatus: AllocationStatus;
  pendingReason: string | null;
  createdAt: string;
  assignments: AssignedProviderSummary[];
}

export interface ProviderLeadItemDto {
  assignmentId: number;
  leadId: number;
  customerName: string;
  mobileNumber: string;
  city: string;
  serviceCode: string;
  serviceName: string;
  description: string;
  isMandatory: boolean;
  notificationStatus: NotificationStatus;
  notificationError: string | null;
  retryCount: number;
  assignedAt: string;
  leadCreatedAt: string;
}

export interface ProviderDashboardDto {
  id: number;
  name: string;
  email: string;
  servicesOffered: string[];
  serviceCodes: string[];
  monthlyQuota: number;
  leadsReceived: number;
  remainingQuota: number;
  active: boolean;
  subscriptionStatus: SubscriptionStatus;
  totalMatchingLeads: number;
  totalPages: number;
  leads: ProviderLeadItemDto[];
}

export interface DashboardSummary {
  totalProviders: number;
  activeProviders: number;
  totalMonthlyCapacity: number;
  totalLeadsReceived: number;
  totalRemainingQuota: number;
  pendingAllocations: number;
  failedNotifications: number;
}

export interface DashboardResponse {
  summary: DashboardSummary;
  providers: ProviderDashboardDto[];
  page: number;
  size: number;
  search: string;
  serviceCode: string;
  generatedAt: string;
}

export interface FailedNotificationDto {
  assignmentId: number;
  leadId: number;
  customerName: string;
  mobileNumber: string;
  serviceCode: string;
  serviceName: string;
  providerId: number;
  providerName: string;
  providerEmail: string;
  isMandatory: boolean;
  notificationStatus: NotificationStatus;
  notificationError: string | null;
  retryCount: number;
  assignedAt: string;
}

export interface BatchTestResult {
  requested: number;
  allocated: number;
  pending: number;
  duplicateRejected: number;
  errors: number;
  durationMs: number;
  outcomes: Array<{
    index: number;
    status: string;
    leadId: number | null;
    serviceCode: string;
    mobileNumber: string;
    assignedProviders: string[];
    message: string;
  }>;
}

export interface WebhookSimulateResult {
  scenario: string;
  httpStatus: number;
  eventId: string;
  externalOrderId: string;
  signatureUsed: string;
  signatureValid: boolean;
  webhookResponse: Record<string, unknown>;
  firstAttemptResponse: Record<string, unknown> | null;
  message: string;
}

export interface PaymentDto {
  id: number;
  providerId: number;
  providerName: string;
  amount: number;
  status: PaymentStatus;
  externalOrderId: string;
  createdAt: string;
  updatedAt: string;
}

export interface WebhookEventDto {
  id: number;
  eventId: string;
  paymentId: number | null;
  externalOrderId: string | null;
  providerName: string | null;
  eventType: string;
  signatureValid: boolean;
  status: WebhookEventStatus;
  payload: string;
  processedAt: string;
}

export interface PaymentEventsResponse {
  payments: PaymentDto[];
  webhookEvents: WebhookEventDto[];
}

export interface NotificationConfigDto {
  failNextLead: boolean;
  failureRatePercent: number;
}
