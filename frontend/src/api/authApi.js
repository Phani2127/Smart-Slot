import { apiHelper } from './apiHelper';

export const authApi = {
  register: (payload) => apiHelper.post('/api/auth/register', payload).then((r) => r.data),
  login: (payload) => apiHelper.post('/api/auth/login', payload).then((r) => r.data),
  refresh: () => apiHelper.post('/api/auth/refresh').then((r) => r.data),
  logout: () => apiHelper.post('/api/auth/logout').then((r) => r.data),
  logoutAll: () => apiHelper.post('/api/auth/logout-all').then((r) => r.data),
  listSessions: () => apiHelper.get('/api/auth/sessions').then((r) => r.data),
  revokeSession: (id) => apiHelper.delete(`/api/auth/sessions/${id}`).then((r) => r.data),
  verifyEmail: (otp) => apiHelper.post('/api/auth/verify-email', { otp }).then((r) => r.data),
  resendVerificationOtp: () =>
    apiHelper.post('/api/auth/resend-verification-otp').then((r) => r.data),
  forgotPassword: (email) =>
    apiHelper.post('/api/auth/forgot-password', { email }).then((r) => r.data),
  resetPassword: (payload) =>
    apiHelper.post('/api/auth/reset-password', payload).then((r) => r.data),
};
