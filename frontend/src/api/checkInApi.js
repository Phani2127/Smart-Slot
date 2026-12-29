import { apiHelper } from './apiHelper';

export const checkInApi = {
  getShopInfo: (token) =>
    apiHelper.get(`/api/check-in/${encodeURIComponent(token)}`).then((r) => r.data),
  listEligibleAppointments: (token) =>
    apiHelper.get(`/api/check-in/${encodeURIComponent(token)}/appointments`).then((r) => r.data),
  confirmCheckIn: (token, appointmentId) =>
    apiHelper
      .post(`/api/check-in/${encodeURIComponent(token)}/confirm`, { appointmentId })
      .then((r) => r.data),
};
