import { apiRequest } from './apiClient';

export interface UserProfile {
  id: number;
  email: string;
  fullName: string;
  phone?: string;
  birthDate?: string;
  role: string;
}

export type FontSizeOption = 'SMALL' | 'MEDIUM' | 'LARGE';

export interface UserPreferences {
  fontSize: FontSizeOption;
  simpleMode: boolean;
  voiceEnabled: boolean;
  highContrast: boolean;
  reminderLeadTimeMinutes: number;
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
