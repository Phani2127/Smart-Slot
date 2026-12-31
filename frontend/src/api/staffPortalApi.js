import { apiHelper } from './apiHelper';
import { triggerBlobDownload } from './receiptApi';

export const staffPortalApi = {
  getInfo: (token) =>
    apiHelper.get(`/api/staff/${encodeURIComponent(token)}`).then((r) => r.data),
  sendOtp: (token) =>
    apiHelper.post(`/api/staff/${encodeURIComponent(token)}/otp/send`).then((r) => r.data),
  verifyOtp: (token, otp) =>
    apiHelper.post(`/api/staff/${encodeURIComponent(token)}/otp/verify`, { otp }).then((r) => r.data),
  logout: (token) =>
    apiHelper.post(`/api/staff/${encodeURIComponent(token)}/logout`).then((r) => r.data),
  listAppointments: (token) =>
    apiHelper.get(`/api/staff/${encodeURIComponent(token)}/appointments`).then((r) => r.data),
  completeAppointment: (token, appointmentId, note) =>
    apiHelper
      .post(`/api/staff/${encodeURIComponent(token)}/appointments/${appointmentId}/complete`, {
        note: note || '',
      })
      .then((r) => r.data),
  completeAndBillAppointment: (token, appointmentId, receiptPayload) =>
    apiHelper
      .post(
        `/api/staff/${encodeURIComponent(token)}/appointments/${appointmentId}/complete-and-bill`,
        receiptPayload
      )
      .then((r) => r.data),
  getAppointmentReceipt: (token, appointmentId) =>
    apiHelper
      .get(`/api/staff/${encodeURIComponent(token)}/appointments/${appointmentId}/receipt`)
      .then((r) => r.data),
  downloadAppointmentReceiptPdf: async (token, appointmentId, receiptNumber) => {
    const res = await apiHelper.get(
      `/api/staff/${encodeURIComponent(token)}/appointments/${appointmentId}/receipt/pdf`,
      null,
      'blob'
    );
    triggerBlobDownload(res.data, `SmartSlot-${receiptNumber || 'receipt'}.pdf`);
  },
  cancelAppointment: (token, appointmentId, note) =>
    apiHelper
      .post(`/api/staff/${encodeURIComponent(token)}/appointments/${appointmentId}/cancel`, {
        note: note || '',
      })
      .then((r) => r.data),
};
