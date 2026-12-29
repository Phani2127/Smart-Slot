import { apiHelper, cleanParams } from './apiHelper';

export const appointmentApi = {
  create: (payload) => apiHelper.post('/api/appointments', payload).then((r) => r.data),
  listMine: (params) =>
    apiHelper.get('/api/customer/appointments', cleanParams(params)).then((r) => r.data),
  cancel: (id, reason) =>
    apiHelper
      .put(`/api/customer/appointments/${id}/cancel`, { reason: reason || '' })
      .then((r) => r.data),
  reschedule: (id, payload) =>
    apiHelper.put(`/api/customer/appointments/${id}/reschedule`, payload).then((r) => r.data),
};
