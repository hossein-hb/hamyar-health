import { apiRequest } from './apiClient';

export interface PaymentResponse {
  id: number;
  userId?: number;
  amount: number | string;
  currency?: string;
  status: string;
  gateway?: string | null;
  gatewayReference?: string | null;
  description?: string | null;
  createdAt?: string;
  updatedAt?: string;
  paidAt?: string | null;
  purpose?: string | null;
  fundingSource?: string | null;
  appointmentId?: number | null;
  appointmentStatus?: string | null;
  doctorId?: number | null;
  doctorAllocationAmount?: number | string | null;
  hamyarCommissionAmount?: number | string | null;
  commissionRate?: number | string | null;
}

export const paymentService = {
  payAppointmentFromWallet: (appointmentId: number) =>
    apiRequest<PaymentResponse>(`/payments/appointments/${appointmentId}/wallet`, {
      method: 'POST'
    })
};
