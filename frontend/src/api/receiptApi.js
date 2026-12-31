import { apiHelper, cleanParams } from './apiHelper';

export function triggerBlobDownload(blob, filename) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export const receiptApi = {
  // Owner endpoints
  listOwnerReceipts: (params) =>
    apiHelper.get('/api/owner/receipts', cleanParams(params)).then((r) => r.data),
  getOwnerReceipt: (receiptId) =>
    apiHelper.get(`/api/owner/receipts/${receiptId}`).then((r) => r.data),
  getOwnerReceiptByAppointment: (appointmentId) =>
    apiHelper.get(`/api/owner/receipts/appointment/${appointmentId}`).then((r) =>
      r.status === 204 ? null : r.data
    ),
  issueOwnerReceipt: (appointmentId, payload) =>
    apiHelper.post(`/api/owner/receipts/appointment/${appointmentId}/issue`, payload).then((r) => r.data),
  recordPayment: (receiptId, payload) =>
    apiHelper.post(`/api/owner/receipts/${receiptId}/payments`, payload).then((r) => r.data),
  shareReceipt: (receiptId) =>
    apiHelper.post(`/api/owner/receipts/${receiptId}/share`).then((r) => r.data),
  downloadOwnerPdf: async (receiptId, receiptNumber) => {
    const res = await apiHelper.get(`/api/owner/receipts/${receiptId}/pdf`, null, 'blob');
    triggerBlobDownload(res.data, `SmartSlot-${receiptNumber || 'receipt'}.pdf`);
  },

  // Customer endpoints
  listCustomerReceipts: (params) =>
    apiHelper.get('/api/customer/receipts', cleanParams(params)).then((r) => r.data),
  getCustomerReceiptByAppointment: (appointmentId) =>
    apiHelper.get(`/api/customer/receipts/appointment/${appointmentId}`).then((r) =>
      r.status === 204 ? null : r.data
    ),
  downloadCustomerPdf: async (receiptId, receiptNumber) => {
    const res = await apiHelper.get(`/api/customer/receipts/${receiptId}/pdf`, null, 'blob');
    triggerBlobDownload(res.data, `SmartSlot-${receiptNumber || 'receipt'}.pdf`);
  },

  // Public share link endpoints
  getPublicReceipt: (shareToken) =>
    apiHelper.get(`/api/receipts/public/${encodeURIComponent(shareToken)}`).then((r) => r.data),
  downloadPublicPdf: async (shareToken, receiptNumber) => {
    const res = await apiHelper.get(
      `/api/receipts/public/${encodeURIComponent(shareToken)}/pdf`,
      null,
      'blob'
    );
    triggerBlobDownload(res.data, `SmartSlot-${receiptNumber || 'receipt'}.pdf`);
  },

  // Admin endpoints
  getAdminReceiptByAppointment: (appointmentId) =>
    apiHelper.get(`/api/admin/receipts/appointment/${appointmentId}`).then((r) =>
      r.status === 204 ? null : r.data
    ),
  issueAdminReceipt: (appointmentId, payload) =>
    apiHelper.post(`/api/admin/receipts/appointment/${appointmentId}/issue`, payload).then((r) => r.data),
  recordAdminPayment: (receiptId, payload) =>
    apiHelper.post(`/api/admin/receipts/${receiptId}/payments`, payload).then((r) => r.data),
  shareAdminReceipt: (receiptId) =>
    apiHelper.post(`/api/admin/receipts/${receiptId}/share`).then((r) => r.data),
  downloadAdminPdf: async (receiptId, receiptNumber) => {
    const res = await apiHelper.get(`/api/admin/receipts/${receiptId}/pdf`, null, 'blob');
    triggerBlobDownload(res.data, `SmartSlot-${receiptNumber || 'receipt'}.pdf`);
  },
};
