import { apiHelper } from './apiHelper';

export const reviewApi = {
  create: (payload) => apiHelper.post('/api/reviews', payload).then((r) => r.data),
};

export const complaintApi = {
  create: (payload) => apiHelper.post('/api/complaints', payload).then((r) => r.data),
};
