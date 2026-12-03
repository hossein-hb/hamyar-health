export type UserRole = 'PATIENT' | 'ELDERLY' | 'DOCTOR' | 'ADMIN';

export interface User {
  id: number;
  email: string;
  fullName: string;
  role: UserRole;
  phone?: string;
  birthDate?: string;
  medicalLicense?: string;
  specialtyId?: number;
  createdAt?: string;
}

export interface AuthTokens {
  accessToken?: string;
  refreshToken?: string;
  tokenType: string;
  expiresIn: number;
}

export interface AuthResponse {
  user: User | null;
  accessToken?: string;
  refreshToken?: string;
  tokenType: string;
  expiresIn: number;
  pendingVerification?: boolean;
  message?: string;
}

export interface ApiFieldError {
  field: string;
  message: string;
}

export interface ApiErrorResponse {
  timestamp?: string;
  status: number;
  code: string;
  message: string;
  fieldErrors?: ApiFieldError[];
}

export type OtpPurpose = 'REGISTRATION' | 'PASSWORD_RESET';

export interface SendOtpRequest {
  email: string;
  purpose?: OtpPurpose;
}

export interface OtpTokenResponse {
  token: string;
  message: string;
  expiresIn?: number;
  success?: boolean;
}

export interface VerifyOtpRequest {
  email: string;
  code: string;
  requestToken: string;
  purpose?: OtpPurpose;
}

export interface VerifyOtpResponse {
  verified: boolean;
  token?: string; // signupToken or resetToken returned by backend
  verificationToken?: string; // alias for backwards compatibility
  message: string;
}

export interface RegisterRequest {
  email: string;
  password: string;
  fullName: string;
  nationalId: string;
  role: UserRole;
  phone?: string;
  birthDate?: string;
  signupToken: string;
  verificationToken?: string;
  otpCode?: string;
  // Doctor fields (POST /auth/doctor/register)
  licenseNumber?: string;
  specialtyId?: number;
  medicalLicense?: string; // alias for licenseNumber
}

export interface ResetPasswordRequest {
  email: string;
  token: string;
  newPassword: string;
  otp?: string;
  verificationToken?: string;
}

export type PasswordResetRequest = ResetPasswordRequest;

export interface PasswordResetResponse {
  success: boolean;
  message: string;
  accessToken?: string;
  refreshToken?: string;
  tokenType?: string;
  expiresIn?: number;
  user?: User;
}
