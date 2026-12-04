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
}

// The backend currently requires this legacy field. Keep it internal until its DTO changes.
type PreferencesRequest = UserPreferences & { reminderLeadTimeMinutes: number };
type PreferencesResponse = UserPreferences & { reminderLeadTimeMinutes: number };
let legacyReminderLeadTimeMinutes = 60;

const readPreferences = async (): Promise<UserPreferences> => {
  const response = await apiRequest<PreferencesResponse>('/users/me/preferences');
  if (Number.isFinite(response.reminderLeadTimeMinutes)) {
    legacyReminderLeadTimeMinutes = response.reminderLeadTimeMinutes;
  }
  const { reminderLeadTimeMinutes: _legacy, ...preferences } = response;
  return preferences;
};

const writePreferences = async (payload: UserPreferences): Promise<UserPreferences> => {
  const response = await apiRequest<PreferencesResponse>('/users/me/preferences', {
    method: 'PUT',
    body: { ...payload, reminderLeadTimeMinutes: legacyReminderLeadTimeMinutes } satisfies PreferencesRequest
  });
  return readResponsePreferences(response);
};

const readResponsePreferences = ({ reminderLeadTimeMinutes: _legacy, ...preferences }: PreferencesResponse) => {
  return preferences;
};

export const userService = {
  getProfile: () => apiRequest<UserProfile>('/users/me'),

  updateProfile: (payload: { fullName: string; phone?: string; birthDate?: string }) =>
    apiRequest<UserProfile>('/users/me', { method: 'PUT', body: payload }),

  changePassword: (payload: { currentPassword: string; newPassword: string }) =>
    apiRequest<void>('/users/me/password', { method: 'PUT', body: payload }),

  getPreferences: readPreferences,

  updatePreferences: writePreferences,

  exportData: () => apiRequest<unknown>('/users/me/data-export'),

  deleteAccount: () => apiRequest<void>('/users/me', { method: 'DELETE' })
};
