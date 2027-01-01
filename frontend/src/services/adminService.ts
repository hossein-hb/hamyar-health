import { apiRequest } from './apiClient';
import type {
  AppointmentStatus,
  AppointmentSummary,
  DoctorProfile,
  PageResponse,
  Specialty
} from './appointmentService';

export interface AdminAppointmentListParams {
  status?: AppointmentStatus[];
  from?: string;
  to?: string;
  patientId?: number;
  doctorId?: number;
  page?: number;
  size?: number;
}

export type AdminTransactionPurpose = 'WALLET_TOP_UP' | 'APPOINTMENT';
export type AdminTransactionStatus =
  | 'PENDING'
  | 'APPROVED'
  | 'REJECTED'
  | 'CANCELED'
  | 'EXPIRED'
  | 'PARTIALLY_REFUNDED'
  | 'REFUNDED';

export interface AdminTransactionListParams {
  purpose?: AdminTransactionPurpose;
  status?: AdminTransactionStatus;
  from?: string;
  to?: string;
  userId?: number;
  doctorId?: number;
  appointmentId?: number;
  q?: string;
  page?: number;
  size?: number;
}

export interface AdminTransactionItem {
  id: number;
  amount: number | string;
  currency?: string;
  status: AdminTransactionStatus | string;
  purpose: AdminTransactionPurpose | string;
  fundingSource?: string | null;
  userId?: number | null;
  userName?: string | null;
  doctorId?: number | null;
  doctorName?: string | null;
  appointmentId?: number | null;
  appointmentStatus?: string | null;
  gateway?: string | null;
  gatewayReference?: string | null;
  description?: string | null;
  createdAt?: string;
  paidAt?: string | null;
}

export type ReviewModerationStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

export interface CommissionPolicy {
  id: number;
  version: number;
  rate: number | string;
  active: boolean;
  createdAt: string;
}

export interface AdminUserItem {
  id: number;
  role: string;
  fullName: string;
  email: string;
  phone?: string | null;
  isActive: boolean;
  createdAt?: string | null;
  lastLoginAt?: string | null;
}

export interface AssessmentScenario {
  scenarioId: string;
  inputText: string;
  expectedSpecialtyId?: number | null;
  expectedEmergency: boolean;
}

export interface AdminReviewItem {
  id: number;
  appointmentId: number;
  doctorId: number;
  doctorName?: string | null;
  patientId: number;
  patientName?: string | null;
  rating: number;
  comment?: string | null;
  moderationStatus: ReviewModerationStatus;
  createdAt: string;
  moderatedAt?: string | null;
  moderatorId?: number | null;
  moderatorName?: string | null;
}

export const adminService = {
  listDoctors: (params: { status?: string; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.status) query.set('status', params.status);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<DoctorProfile>>(`/admin/doctors${qs ? `?${qs}` : ''}`);
  },

  verifyDoctor: (id: number) =>
    apiRequest<DoctorProfile>(`/admin/doctors/${id}/verify`, { method: 'PATCH' }),

  rejectDoctor: (id: number, reason?: string) =>
    apiRequest<DoctorProfile>(`/admin/doctors/${id}/reject`, {
      method: 'PATCH',
      body: reason ? { reason } : undefined
    }),

  listUsers: (
    params: {
      q?: string;
      role?: string;
      isActive?: boolean;
      page?: number;
      size?: number;
    } = {}
  ) => {
    const query = new URLSearchParams();
    if (params.q) query.set('q', params.q);
    if (params.role) query.set('role', params.role);
    if (params.isActive !== undefined) query.set('isActive', String(params.isActive));
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<AdminUserItem>>(`/admin/users${qs ? `?${qs}` : ''}`);
  },

  updateUserStatus: (id: number, payload: { isActive: boolean }) =>
    apiRequest<void>(`/admin/users/${id}/status`, {
      method: 'PATCH',
      body: payload
    }),

  listReviews: (
    params: { status?: ReviewModerationStatus; page?: number; size?: number } = {}
  ) => {
    const query = new URLSearchParams();
    if (params.status) query.set('status', params.status);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<AdminReviewItem>>(`/admin/reviews${qs ? `?${qs}` : ''}`);
  },

  getReview: (id: number) => apiRequest<AdminReviewItem>(`/admin/reviews/${id}`),

  approveReview: (id: number) =>
    apiRequest<AdminReviewItem>(`/admin/reviews/${id}/approve`, { method: 'PATCH' }),

  rejectReview: (id: number) =>
    apiRequest<AdminReviewItem>(`/admin/reviews/${id}/reject`, { method: 'PATCH' }),

  createSpecialty: (payload: { name: string; slug: string }) =>
    apiRequest<Specialty>('/admin/specialties', {
      method: 'POST',
      body: payload
    }),

  updateSpecialty: (id: number, payload: { name: string; slug: string }) =>
    apiRequest<Specialty>(`/admin/specialties/${id}`, {
      method: 'PUT',
      body: payload
    }),

  listAssessmentScenarios: () =>
    apiRequest<AssessmentScenario[]>('/admin/assessment-scenarios'),

  getCommissionPolicy: () =>
    apiRequest<CommissionPolicy>('/financial/admin/commission-policy'),

  createCommissionPolicy: (rate: string) =>
    apiRequest<CommissionPolicy>('/financial/admin/commission-policy', {
      method: 'POST',
      body: { rate }
    }),

  listTransactions: (params: AdminTransactionListParams = {}) => {
    const query = new URLSearchParams();
    if (params.purpose) query.set('purpose', params.purpose);
    if (params.status) query.set('status', params.status);
    if (params.from !== undefined) query.set('from', params.from);
    if (params.to !== undefined) query.set('to', params.to);
    if (params.userId !== undefined) query.set('userId', String(params.userId));
    if (params.doctorId !== undefined) query.set('doctorId', String(params.doctorId));
    if (params.appointmentId !== undefined) query.set('appointmentId', String(params.appointmentId));
    if (params.q) query.set('q', params.q);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<AdminTransactionItem>>(
      `/admin/transactions${qs ? `?${qs}` : ''}`
    );
  },

  listAppointments: (params: AdminAppointmentListParams = {}) => {
    const query = new URLSearchParams();
    (params.status ?? []).forEach((status) => query.append('status', status));
    if (params.from !== undefined) query.set('from', params.from);
    if (params.to !== undefined) query.set('to', params.to);
    if (params.patientId !== undefined) query.set('patientId', String(params.patientId));
    if (params.doctorId !== undefined) query.set('doctorId', String(params.doctorId));
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<AppointmentSummary>>(
      `/admin/appointments${qs ? `?${qs}` : ''}`
    );
  },

  cancelAppointmentAsAdmin: (id: number, reason?: string) =>
    apiRequest<unknown>(`/appointments/admin/${id}/cancel`, {
      method: 'PATCH',
      body: reason !== undefined ? { reason } : undefined
    }),

  approveEmergencyExemption: (id: number, reason: string) =>
    apiRequest<unknown>(`/appointments/admin/${id}/emergency-exemption`, {
      method: 'PATCH',
      body: { reason }
    })
};
