import { apiRequest } from './apiClient';
import type { DoctorProfile, PageResponse, Specialty } from './appointmentService';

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
    })
};
