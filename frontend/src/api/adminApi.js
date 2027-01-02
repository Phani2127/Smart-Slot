import { apiHelper, cleanParams } from './apiHelper';

export const adminApi = {
  getDashboard: () => apiHelper.get('/api/admin/dashboard').then((r) => r.data),
  getDashboardInsights: (range = 'WEEK') =>
    apiHelper.get('/api/admin/dashboard/insights', { range }).then((r) => r.data),
  getAiBrief: (range = 'WEEK') =>
    apiHelper.post('/api/admin/dashboard/ai-brief', null, { params: { range } }).then((r) => r.data),
  askDashboardAi: (question, range = 'WEEK') =>
    apiHelper
      .post('/api/admin/dashboard/ask', { question }, { params: { range } })
      .then((r) => r.data),
  askAssistant: (question, range = 'MONTH') =>
    apiHelper
      .post('/api/admin/assistant/ask', { question }, { params: { range } })
      .then((r) => r.data),

  // Settings
  getSettings: () => apiHelper.get('/api/admin/settings').then((r) => r.data),
  updateSettings: (payload) => apiHelper.put('/api/admin/settings', payload).then((r) => r.data),

  // Shops
  listShops: (params) =>
    apiHelper.get('/api/admin/shops', cleanParams(params)).then((r) => r.data),
  getShopDetail: (id) =>
    apiHelper.get(`/api/admin/shops/${id}`).then((r) => r.data),
  verifyShopWithAi: (id) =>
    apiHelper.post(`/api/admin/shops/${id}/ai-verify`).then((r) => r.data),
  approveShop: (id) =>
    apiHelper.put(`/api/admin/shops/${id}/approve`).then((r) => r.data),
  rejectShop: (id, reason) =>
    apiHelper.put(`/api/admin/shops/${id}/reject`, { reason }).then((r) => r.data),
  updateShopStatus: (id, active) =>
    apiHelper.put(`/api/admin/shops/${id}/status`, { active }).then((r) => r.data),

  // Users
  listUsers: (params) =>
    apiHelper.get('/api/admin/users', cleanParams(params)).then((r) => r.data),
  blockUser: (id, reason) =>
    apiHelper.put(`/api/admin/users/${id}/block`, { reason: reason || '' }).then((r) => r.data),
  unblockUser: (id) =>
    apiHelper.put(`/api/admin/users/${id}/unblock`).then((r) => r.data),

  // Appointments
  listAppointments: (params) =>
    apiHelper.get('/api/admin/appointments', cleanParams(params)).then((r) => r.data),
  updateAppointmentStatus: (id, payload) =>
    apiHelper.put(`/api/admin/appointments/${id}/status`, payload).then((r) => r.data),
  completeAndBillAppointment: (id, payload) =>
    apiHelper.post(`/api/admin/appointments/${id}/complete-and-bill`, payload).then((r) => r.data),

  // Complaints
  listComplaints: (params) =>
    apiHelper.get('/api/admin/complaints', cleanParams(params)).then((r) => r.data),
  updateComplaint: (id, payload) =>
    apiHelper.put(`/api/admin/complaints/${id}`, payload).then((r) => r.data),

  // Categories
  createCategory: (payload) =>
    apiHelper.post('/api/admin/categories', payload).then((r) => r.data),
  updateCategory: (id, payload) =>
    apiHelper.put(`/api/admin/categories/${id}`, payload).then((r) => r.data),
  patchCategory: (id, payload) =>
    apiHelper.patch(`/api/admin/categories/${id}`, payload).then((r) => r.data),
};
