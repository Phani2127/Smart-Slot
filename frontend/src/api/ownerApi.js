import { apiHelper, cleanParams } from './apiHelper';

export const ownerApi = {
  // Shops
  listShops: () => apiHelper.get('/api/owner/shops').then((r) => r.data),
  getShop: (id) => apiHelper.get(`/api/owner/shops/${id}`).then((r) => r.data),
  createShop: (payload) => apiHelper.post('/api/owner/shops', payload).then((r) => r.data),
  updateShop: (id, payload) =>
    apiHelper.put(`/api/owner/shops/${id}`, payload).then((r) => r.data),
  uploadShopImage: (id, file, isPrimary = false) => {
    const formData = new FormData();
    formData.append('file', file);
    return apiHelper
      .post(`/api/owner/shops/${id}/images`, formData, {
        params: { primary: isPrimary },
        headers: { 'Content-Type': 'multipart/form-data' },
      })
      .then((r) => r.data);
  },
  deleteShopImage: (shopId, imageId) =>
    apiHelper.delete(`/api/owner/shops/${shopId}/images/${imageId}`).then((r) => r.data),

  // Services
  listServices: (shopId) =>
    apiHelper.get(`/api/owner/shops/${shopId}/services`).then((r) => r.data),
  createService: (shopId, payload) =>
    apiHelper.post(`/api/owner/shops/${shopId}/services`, payload).then((r) => r.data),
  updateService: (shopId, serviceId, payload) =>
    apiHelper
      .put(`/api/owner/shops/${shopId}/services/${serviceId}`, payload)
      .then((r) => r.data),
  toggleServiceStatus: (shopId, serviceId, active) =>
    apiHelper
      .patch(`/api/owner/shops/${shopId}/services/${serviceId}/status`, null, false, undefined, {
        active,
      })
      .then((r) => r.data),

  // Employees
  listEmployees: (shopId) =>
    apiHelper.get(`/api/owner/shops/${shopId}/employees`).then((r) => r.data),
  createEmployee: (shopId, payload) =>
    apiHelper.post(`/api/owner/shops/${shopId}/employees`, payload).then((r) => r.data),
  updateEmployee: (shopId, empId, payload) =>
    apiHelper
      .put(`/api/owner/shops/${shopId}/employees/${empId}`, payload)
      .then((r) => r.data),
  assignServiceToEmployee: (shopId, empId, serviceId, available = true) =>
    apiHelper
      .post(`/api/owner/shops/${shopId}/employees/${empId}/services`, { serviceId, available })
      .then((r) => r.data),
  unassignServiceFromEmployee: (shopId, empId, serviceId) =>
    apiHelper
      .delete(`/api/owner/shops/${shopId}/employees/${empId}/services`, undefined, {}, {
        serviceId,
      })
      .then((r) => r.data),
  regenerateEmployeePortalLink: (shopId, empId) =>
    apiHelper
      .post(`/api/owner/shops/${shopId}/employees/${empId}/regenerate-portal-link`)
      .then((r) => r.data),

  // Shop availability
  getShopWorkingHours: (shopId) =>
    apiHelper.get(`/api/owner/shops/${shopId}/working-hours`).then((r) => r.data),
  updateShopWorkingHours: (shopId, payload) =>
    apiHelper.put(`/api/owner/shops/${shopId}/working-hours`, payload).then((r) => r.data),
  listShopBreaks: (shopId) =>
    apiHelper.get(`/api/owner/shops/${shopId}/breaks`).then((r) => r.data),
  createShopBreak: (shopId, payload) =>
    apiHelper.post(`/api/owner/shops/${shopId}/breaks`, payload).then((r) => r.data),
  deleteShopBreak: (shopId, breakId) =>
    apiHelper.delete(`/api/owner/shops/${shopId}/breaks/${breakId}`).then((r) => r.data),
  listShopHolidays: (shopId) =>
    apiHelper.get(`/api/owner/shops/${shopId}/holidays`).then((r) => r.data),
  createShopHoliday: (shopId, payload) =>
    apiHelper.post(`/api/owner/shops/${shopId}/holidays`, payload).then((r) => r.data),
  deleteShopHoliday: (shopId, holidayId) =>
    apiHelper.delete(`/api/owner/shops/${shopId}/holidays/${holidayId}`).then((r) => r.data),
  listBlockedTimes: (shopId) =>
    apiHelper.get(`/api/owner/shops/${shopId}/blocked-times`).then((r) => r.data),
  createBlockedTime: (shopId, payload) =>
    apiHelper.post(`/api/owner/shops/${shopId}/blocked-times`, payload).then((r) => r.data),
  deleteBlockedTime: (shopId, blockedId) =>
    apiHelper.delete(`/api/owner/shops/${shopId}/blocked-times/${blockedId}`).then((r) => r.data),

  // Employee availability
  getEmployeeWorkingHours: (shopId, empId) =>
    apiHelper
      .get(`/api/owner/shops/${shopId}/employees/${empId}/working-hours`)
      .then((r) => r.data),
  updateEmployeeWorkingHours: (shopId, empId, payload) =>
    apiHelper
      .put(`/api/owner/shops/${shopId}/employees/${empId}/working-hours`, payload)
      .then((r) => r.data),
  listEmployeeBreaks: (shopId, empId) =>
    apiHelper.get(`/api/owner/shops/${shopId}/employees/${empId}/breaks`).then((r) => r.data),
  createEmployeeBreak: (shopId, empId, payload) =>
    apiHelper
      .post(`/api/owner/shops/${shopId}/employees/${empId}/breaks`, payload)
      .then((r) => r.data),
  deleteEmployeeBreak: (shopId, empId, breakId) =>
    apiHelper
      .delete(`/api/owner/shops/${shopId}/employees/${empId}/breaks/${breakId}`)
      .then((r) => r.data),
  listEmployeeHolidays: (shopId, empId) =>
    apiHelper.get(`/api/owner/shops/${shopId}/employees/${empId}/holidays`).then((r) => r.data),
  createEmployeeHoliday: (shopId, empId, payload) =>
    apiHelper
      .post(`/api/owner/shops/${shopId}/employees/${empId}/holidays`, payload)
      .then((r) => r.data),
  deleteEmployeeHoliday: (shopId, empId, holidayId) =>
    apiHelper
      .delete(`/api/owner/shops/${shopId}/employees/${empId}/holidays/${holidayId}`)
      .then((r) => r.data),

  // Appointments
  listAppointments: (params) =>
    apiHelper.get('/api/owner/appointments', cleanParams(params)).then((r) => r.data),
  createWalkIn: (payload) =>
    apiHelper.post('/api/owner/appointments/walk-in', payload).then((r) => r.data),
  updateAppointmentStatus: (id, payload) =>
    apiHelper.put(`/api/owner/appointments/${id}/status`, payload).then((r) => r.data),

  // Reviews
  replyReview: (reviewId, reply) =>
    apiHelper.put(`/api/owner/reviews/${reviewId}/reply`, { reply }).then((r) => r.data),
};
