import { apiRequest } from './apiClient';

export interface Specialty {
  id: number;
  name: string;
  slug?: string;
  description?: string;
}

export interface DoctorProfile {
  id: number;
  fullName: string;
  specialtyId: number;
  specialtyName?: string;
  medicalLicense?: string;
  bio?: string;
  clinicAddress?: string;
  city?: string;
  consultationFee?: number;
  supportsVirtual?: boolean;
  supportsInPerson?: boolean;
  averageRating?: number;
  reviewCount?: number;
  verificationStatus?: 'PENDING' | 'VERIFIED' | 'REJECTED';
}

export interface AvailabilitySlot {
  id: number;
  doctorId: number;
  startAt: string;
  endAt: string;
  sessionType: 'VIRTUAL' | 'IN_PERSON';
  isBooked?: boolean;
  isAvailable?: boolean;
}

export interface AppointmentSummary {
  id: number;
  doctorId: number;
  doctorName?: string;
  patientId?: number;
  patientName?: string;
  specialtyName?: string;
  startAt: string;
  endAt?: string;
  sessionType: 'VIRTUAL' | 'IN_PERSON';
  status: 'PENDING' | 'CONFIRMED' | 'CANCELLED' | 'COMPLETED' | 'NO_SHOW';
  meetingLink?: string;
  notes?: string;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export const appointmentService = {
  getSpecialties: () => apiRequest<Specialty[]>('/specialties'),

  searchDoctors: (params: { specialtyId?: number; q?: string; sessionType?: string; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.specialtyId) query.set('specialtyId', String(params.specialtyId));
    if (params.q) query.set('q', params.q);
    if (params.sessionType) query.set('sessionType', params.sessionType);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<DoctorProfile>>(`/doctors${qs ? `?${qs}` : ''}`);
  },

  getDoctorSlots: (doctorId: number, sessionType?: string) => {
    const qs = sessionType ? `?sessionType=${encodeURIComponent(sessionType)}` : '';
    return apiRequest<AvailabilitySlot[]>(`/doctors/${doctorId}/slots${qs}`);
  },

  previewAppointment: (payload: { doctorId: number; slotId: number; sessionType: 'VIRTUAL' | 'IN_PERSON'; notes?: string }) =>
    apiRequest<AppointmentSummary>('/appointments/preview', { method: 'POST', body: payload }),

  bookAppointment: (payload: { doctorId: number; slotId: number; sessionType: 'VIRTUAL' | 'IN_PERSON'; notes?: string }) =>
    apiRequest<AppointmentSummary>('/appointments', { method: 'POST', body: payload }),

  listMyAppointments: (params: { status?: string; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.status) query.set('status', params.status);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<AppointmentSummary>>(`/appointments${qs ? `?${qs}` : ''}`);
  },

  cancelAppointment: (id: number, reason?: string) =>
    apiRequest<AppointmentSummary>(`/appointments/${id}/cancel`, {
      method: 'PATCH',
      body: reason ? { reason } : {}
    }),

  // Doctor-specific endpoints
  getDoctorOwnProfile: () => apiRequest<DoctorProfile>('/doctors/me/profile'),

  getDoctorOwnAppointments: (params: { status?: string; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.status) query.set('status', params.status);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<AppointmentSummary>>(`/doctors/me/appointments${qs ? `?${qs}` : ''}`);
  },

  getDoctorOwnSlots: (onlyOpen = false) =>
    apiRequest<AvailabilitySlot[]>(`/doctors/me/slots?onlyOpen=${onlyOpen}`),

  createDoctorSlot: (payload: { startAt: string; endAt: string; sessionType: 'VIRTUAL' | 'IN_PERSON' }) =>
    apiRequest<AvailabilitySlot>('/doctors/me/slots', { method: 'POST', body: payload }),

  deleteDoctorSlot: (slotId: number) =>
    apiRequest<void>(`/doctors/me/slots/${slotId}`, { method: 'DELETE' })
};
