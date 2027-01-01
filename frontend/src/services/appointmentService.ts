import { apiRequest } from './apiClient';
import type { PageEnvelope } from './pagination';

export interface Specialty {
  id: number;
  name: string;
  slug?: string;
  description?: string;
}

export interface DoctorAddress {
  province?: string | null;
  city?: string | null;
  district?: string | null;
  addressLine?: string | null;
  postalCode?: string | null;
  lat?: number | null;
  lng?: number | null;
}

/** A saved address of the signed-in doctor (API AddressResponse). */
export interface SavedAddress {
  id?: number;
  label?: string | null;
  phone?: string | null;
  isPrimary: boolean;
  cityId?: number | null;
  province?: string | null;
  city?: string | null;
  district?: string | null;
  addressLine?: string | null;
  postalCode?: string | null;
  lat?: number | string | null;
  lng?: number | string | null;
}

/** Body of POST/PUT /doctors/me/addresses (API AddressRequest). */
export interface SavedAddressRequest {
  label?: string;
  phone?: string;
  cityId: number;
  district?: string;
  addressLine?: string;
  postalCode?: string;
  lat?: number;
  lng?: number;
  isPrimary?: boolean;
}

export interface DoctorReview {
  id: number;
  rating: number;
  comment?: string | null;
  moderationStatus?: 'PENDING' | 'APPROVED' | 'REJECTED';
  createdAt: string;
}

export interface DoctorProfile {
  id: number;
  name: string;
  fullName?: string;
  specialty?: Specialty;
  specialtyId?: number;
  specialtyName?: string;
  licenseNumber?: string;
  medicalLicense?: string;
  email?: string;
  bio?: string;
  clinicAddress?: string;
  address?: DoctorAddress | null;
  city?: string;
  consultationFee?: number;
  inPersonFee?: number | string | null;
  virtualFee?: number | string | null;
  currency?: string | null;
  supportsVirtual?: boolean;
  supportsInPerson?: boolean;
  isAcceptingBookings?: boolean;
  ratingAverage?: number | null;
  ratingCount?: number | null;
  averageRating?: number;
  reviewCount?: number;
  verificationStatus?: 'PENDING' | 'VERIFIED' | 'REJECTED';
  verifiedAt?: string | null;
  rejectionReason?: string | null;
  // Server-computed start of the earliest bookable window; null means "no free appointment now".
  firstAvailableSlot?: string | null;
}

/** Booking state of one availability slot, as computed by the backend (API 3.4.4). */
export type SlotStatus = 'AVAILABLE' | 'BOOKED' | 'UNAVAILABLE' | 'PAST';

export interface AvailabilitySlot {
  id: number;
  doctorId?: number;
  startAt: string;
  endAt: string;
  sessionType: 'VIRTUAL' | 'IN_PERSON' | 'BOTH';
  locationAddress?: string | null;
  meetingUrl?: string | null;
  isBookable?: boolean;
  isOpen?: boolean;
  isBooked?: boolean;
  isAvailable?: boolean;
  bookedAppointmentId?: number | null;
  status?: SlotStatus;
}

export type AppointmentStatus =
  | 'PENDING'
  | 'PENDING_PAYMENT'
  | 'CONFIRMED'
  | 'CANCELLED'
  | 'COMPLETED'
  | 'EXPIRED'
  | 'NO_SHOW';

export interface DoctorSummary {
  id: number;
  name: string;
  specialty?: Specialty;
}

export interface PatientSummary {
  id: number;
  name: string;
}

export type AppointmentPaymentStatus =
  | 'PENDING'
  | 'APPROVED'
  | 'REJECTED'
  | 'CANCELED'
  | 'EXPIRED'
  | 'PARTIALLY_REFUNDED'
  | 'REFUNDED';

export interface AppointmentPaymentSummary {
  status: AppointmentPaymentStatus;
  amount: number | string;
  currency: string;
  paidAt?: string | null;
  doctorAllocationAmount?: number | string | null;
  hamyarCommissionAmount?: number | string | null;
  commissionRate?: number | string | null;
}

export interface AppointmentSummary {
  id: number;
  doctorId?: number;
  doctorName?: string;
  doctor?: DoctorSummary;
  patientId?: number;
  patientName?: string;
  patient?: PatientSummary | null;
  specialtyName?: string;
  startAt: string;
  endAt?: string;
  sessionType: 'VIRTUAL' | 'IN_PERSON';
  status: AppointmentStatus;
  meetingLink?: string;
  notes?: string;
  priceAmount?: number | string | null;
  priceCurrency?: string | null;
  paymentExpiresAt?: string | null;
  reminderIds?: number[];
  assessmentShared?: boolean;
  rescheduledFromId?: number | null;
  cancelledAt?: string | null;
  cancellationReason?: string | null;
  createdAt?: string;
}

/** Explicit detail contract matching backend AppointmentResponse (API 3.5.4). */
export interface AppointmentDetail {
  id: number;
  status: AppointmentStatus;
  doctor: DoctorSummary;
  patient?: PatientSummary | null;
  startAt: string;
  endAt: string;
  sessionType: 'VIRTUAL' | 'IN_PERSON';
  reason?: string | null;
  assessmentShared?: boolean;
  rescheduledFromId?: number | null;
  cancelledAt?: string | null;
  cancelledBy?: { id: number; name: string } | null;
  cancellationReason?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
  reminderIds?: number[];
  priceAmount?: number | string | null;
  priceCurrency?: string | null;
  paymentExpiresAt?: string | null;
  payment?: AppointmentPaymentSummary | null;
}

export interface SessionMeetingInfo {
  domain?: string;
  appId?: string;
  room?: string;
  token?: string;
  expiresAt?: string;
}

export interface SessionInfo {
  sessionType: 'VIRTUAL' | 'IN_PERSON';
  locationAddress?: string | null;
  joinUrl?: string | null;
  meeting?: SessionMeetingInfo | null;
  startAt: string;
  endAt: string;
  status: string;
}

/** Shared fallback link (Google Meet) of one virtual appointment, API 3.5 fallback link. */
export interface FallbackLinkInfo {
  appointmentId: number;
  url: string;
  expiresAt: string;
}

/** Body of PUT /appointments/{id}/session/fallback-link, submitted by the doctor. */
export interface SubmitFallbackLinkRequest {
  url: string;
}

export interface AppointmentPreview {
  doctor: DoctorSummary;
  slot: {
    id: number;
    startAt: string;
    endAt: string;
  };
  sessionType: 'VIRTUAL' | 'IN_PERSON';
  attendance?: {
    method: 'VIDEO' | 'IN_PERSON';
    locationAddress?: string | null;
    joinUrlAvailableFrom?: string | null;
  };
  assessmentShared?: boolean;
  reminderLeadTimeMinutes?: number;
  priceAmount: number | string;
  priceCurrency: string;
  paymentTimeoutMinutes: number;
}

export interface BookAppointmentResponse {
  id: number;
  status: AppointmentStatus;
  sessionType: 'VIRTUAL' | 'IN_PERSON';
  doctor: {
    id: number;
    name: string;
    specialty?: Specialty;
  };
  startAt: string;
  endAt: string;
  assessmentShared?: boolean;
  rescheduledFromId?: number | null;
  reminderIds?: number[];
  priceAmount: number | string;
  priceCurrency: string;
  paymentExpiresAt?: string | null;
}

/** Kept for existing callers; the shared page envelope type is the single definition. */
export type PageResponse<T> = PageEnvelope<T>;

export interface DoctorPricing {
  doctorId: number;
  inPersonFee: number | null;
  virtualFee: number | null;
  currency: string;
  minFee: number;
  maxFee: number;
}

export interface DoctorPricingUpdateRequest {
  inPersonFee: number | null;
  virtualFee: number | null;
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

  // includeUnavailable also returns booked, closed and past windows, each with its status, so the
  // booking screen can show them as non-selectable instead of hiding them.
  getDoctorSlots: (
    doctorId: number,
    params: {
      from?: string;
      to?: string;
      sessionType?: string;
      includeUnavailable?: boolean;
      page?: number;
      size?: number;
    } = {}
  ) => {
    const query = new URLSearchParams();
    if (params.from) query.set('from', params.from);
    if (params.to) query.set('to', params.to);
    if (params.sessionType) query.set('sessionType', params.sessionType);
    if (params.includeUnavailable) query.set('includeUnavailable', 'true');
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageEnvelope<AvailabilitySlot>>(`/doctors/${doctorId}/slots${qs ? `?${qs}` : ''}`);
  },

  previewAppointment: (payload: { doctorId: number; slotId: number; sessionType: 'VIRTUAL' | 'IN_PERSON' }) =>
    apiRequest<AppointmentPreview>('/appointments/preview', { method: 'POST', body: payload }),

  bookAppointment: (payload: { doctorId: number; slotId: number; sessionType?: 'VIRTUAL' | 'IN_PERSON'; assessmentId?: number; shareSummaryWithDoctor?: boolean; reason?: string }) =>
    apiRequest<BookAppointmentResponse>('/appointments', { method: 'POST', body: payload }),

  listMyAppointments: (params: { status?: string; from?: string; to?: string; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.status) query.set('status', params.status);
    // Send concrete bounds when filters are omitted. The backend's current optional-null query
    // cannot be planned by PostgreSQL when it binds an untyped null timestamp.
    query.set('from', params.from ?? '0001-01-01T00:00:00Z');
    query.set('to', params.to ?? '9999-12-31T23:59:59.999999Z');
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<AppointmentSummary>>(`/appointments${qs ? `?${qs}` : ''}`);
  },

  cancelAppointment: (id: number, reason?: string) =>
    apiRequest<AppointmentDetail>(`/appointments/${id}/cancel`, {
      method: 'PATCH',
      body: reason ? { reason } : {}
    }),

  // Doctor-specific endpoints
  getDoctorOwnProfile: () => apiRequest<DoctorProfile>('/doctors/me/profile'),

  getDoctorOwnPricing: () => apiRequest<DoctorPricing>('/doctors/me/pricing'),

  updateDoctorOwnPricing: (payload: DoctorPricingUpdateRequest) =>
    apiRequest<DoctorPricing>('/doctors/me/pricing', {
      method: 'PUT',
      body: payload
    }),

  getDoctorOwnAppointments: (params: { status?: string; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.status) query.set('status', params.status);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<AppointmentSummary>>(`/doctors/me/appointments${qs ? `?${qs}` : ''}`);
  },

  getDoctorOwnSlots: (onlyOpen = false, params: { page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    query.set('onlyOpen', String(onlyOpen));
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    return apiRequest<PageEnvelope<AvailabilitySlot>>(`/doctors/me/slots?${query.toString()}`);
  },

  getDoctorAddresses: () => apiRequest<SavedAddress[]>('/doctors/me/addresses'),

  createDoctorAddress: (payload: SavedAddressRequest) =>
    apiRequest<SavedAddress>('/doctors/me/addresses', { method: 'POST', body: payload }),

  updateDoctorAddress: (addressId: number, payload: SavedAddressRequest) =>
    apiRequest<SavedAddress>(`/doctors/me/addresses/${addressId}`, { method: 'PUT', body: payload }),

  deleteDoctorAddress: (addressId: number) =>
    apiRequest<void>(`/doctors/me/addresses/${addressId}`, { method: 'DELETE' }),

  createDoctorSlot: (payload: {
    startAt: string;
    endAt: string;
    sessionType: 'VIRTUAL' | 'IN_PERSON' | 'BOTH';
    addressId?: number;
    locationAddress?: string;
    meetingUrl?: string;
  }) => apiRequest<AvailabilitySlot>('/doctors/me/slots', { method: 'POST', body: payload }),

  deleteDoctorSlot: (slotId: number) =>
    apiRequest<void>(`/doctors/me/slots/${slotId}`, { method: 'DELETE' }),

  getAppointment: (id: number) =>
    apiRequest<AppointmentDetail>(`/appointments/${id}`),

  rescheduleAppointment: (id: number, payload: { slotId: number; sessionType?: 'VIRTUAL' | 'IN_PERSON' }) =>
    apiRequest<AppointmentDetail>(`/appointments/${id}/reschedule`, {
      method: 'PATCH',
      body: payload
    }),

  completeAppointment: (id: number) =>
    apiRequest<AppointmentDetail>(`/appointments/${id}/complete`, { method: 'PATCH' }),

  shareAssessmentSummary: (id: number, payload: { assessmentId?: number | null; shareSummaryWithDoctor: boolean }) =>
    apiRequest<AppointmentDetail>(`/appointments/${id}/share-summary`, {
      method: 'PUT',
      body: payload
    }),

  getSessionInfo: (id: number) =>
    apiRequest<SessionInfo>(`/appointments/${id}/session`),

  updateSessionLink: (id: number, payload: { joinUrl: string }) =>
    apiRequest<unknown>(`/appointments/${id}/session/link`, {
      method: 'PUT',
      body: payload
    }),

  // Shared fallback link: the doctor submits it, both parties read the same persisted value.
  getFallbackLink: (appointmentId: number) =>
    apiRequest<FallbackLinkInfo>(`/appointments/${appointmentId}/session/fallback-link`),

  submitFallbackLink: (appointmentId: number, request: SubmitFallbackLinkRequest) =>
    apiRequest<FallbackLinkInfo>(`/appointments/${appointmentId}/session/fallback-link`, {
      method: 'PUT',
      body: { url: request.url }
    }),

  createReview: (id: number, payload: { rating: number; comment?: string }) =>
    apiRequest<DoctorReview>(`/appointments/${id}/review`, {
      method: 'POST',
      body: payload
    }),

  deleteReview: (id: number) =>
    apiRequest<void>(`/reviews/${id}`, { method: 'DELETE' }),

  getDoctorProfile: (id: number) =>
    apiRequest<DoctorProfile>(`/doctors/${id}`),

  findNearbyDoctors: (params: {
    lat: number;
    lng: number;
    radiusKm?: number;
    specialtyId?: number;
    page?: number;
    size?: number;
  }) => {
    const query = new URLSearchParams();
    query.set('lat', String(params.lat));
    query.set('lng', String(params.lng));
    if (params.radiusKm !== undefined) query.set('radiusKm', String(params.radiusKm));
    if (params.specialtyId !== undefined) query.set('specialtyId', String(params.specialtyId));
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    return apiRequest<PageEnvelope<DoctorProfile>>(`/doctors/nearby?${query.toString()}`);
  },

  getNextAvailableSlot: (id: number) =>
    apiRequest<AvailabilitySlot>(`/doctors/${id}/next-available`),

  listDoctorReviews: (id: number, params: { page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<DoctorReview>>(`/doctors/${id}/reviews${qs ? `?${qs}` : ''}`);
  },

  updateDoctorSlot: (
    slotId: number,
    payload: { startAt?: string; endAt?: string; sessionType?: 'VIRTUAL' | 'IN_PERSON' }
  ) =>
    apiRequest<AvailabilitySlot>(`/doctors/me/slots/${slotId}`, {
      method: 'PUT',
      body: payload
    }),

  createDoctorSlotsBulk: (payload: { slots: Array<{ startAt: string; endAt: string; sessionType: 'VIRTUAL' | 'IN_PERSON' }> }) =>
    apiRequest<AvailabilitySlot[]>('/doctors/me/slots/bulk', {
      method: 'POST',
      body: payload
    }),

  getPatientSummary: (appointmentId: number) =>
    apiRequest<unknown>(`/doctors/me/appointments/${appointmentId}/patient-summary`)
};
