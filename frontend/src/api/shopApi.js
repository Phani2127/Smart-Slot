import { apiHelper, cleanParams } from './apiHelper';

export const shopApi = {
  search: (params) => apiHelper.get('/api/shops', cleanParams(params)).then((r) => r.data),
  nearby: (params) => apiHelper.get('/api/shops/nearby', cleanParams(params)).then((r) => r.data),
  getById: (id) => apiHelper.get(`/api/shops/${id}`).then((r) => r.data),
  getServices: (id) => apiHelper.get(`/api/shops/${id}/services`).then((r) => r.data),
  getEmployees: (id) => apiHelper.get(`/api/shops/${id}/employees`).then((r) => r.data),
  getAvailability: (id, params) =>
    apiHelper.get(`/api/shops/${id}/availability`, cleanParams(params)).then((r) => r.data),
  getReviews: (id, params) =>
    apiHelper.get(`/api/shops/${id}/reviews`, cleanParams(params)).then((r) => r.data),
};
