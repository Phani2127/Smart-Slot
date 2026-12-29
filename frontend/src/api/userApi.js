import { apiHelper } from './apiHelper';

export const userApi = {
  getMe: () => apiHelper.get('/api/users/me').then((r) => r.data),
  updateMe: (payload) => apiHelper.put('/api/users/me', payload).then((r) => r.data),
};
