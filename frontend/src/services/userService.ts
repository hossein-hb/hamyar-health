import { apiRequest } from './apiClient';

export interface UserProfile {
  id: number;
  email: string;
  fullName: string;
  phone?: string;
  birthDate?: string;
  role: string;
}

export interface UserPreferences {
  elderlyMode?: boolean;
  highContrast?: boolean;
  fontSizeScale?: number;
  notifyBySms?: boolean;
  notifyByEmail?: boolean;
  notifyFamilyContact?: boolean;
}

export const userService = {
  getProfile: () => apiRequest<UserProfile>('/users/me'),

  updateProfile: (payload: { fullName: string; phone?: string; birthDate?: string }) =>
    apiRequest<UserProfile>('/users/me', { method: 'PUT', body: payload }),

  changePassword: (payload: { currentPassword: string; newPassword: string }) =>
    apiRequest<void>('/users/me/password', { method: 'PUT', body: payload }),

  getPreferences: () => apiRequest<UserPreferences>('/users/me/preferences'),

  updatePreferences: (payload: UserPreferences) =>
    apiRequest<UserPreferences>('/users/me/preferences', { method: 'PUT', body: payload }),

  exportData: () => apiRequest<unknown>('/users/me/data-export'),

  deleteAccount: () => apiRequest<void>('/users/me', { method: 'DELETE' })
};
