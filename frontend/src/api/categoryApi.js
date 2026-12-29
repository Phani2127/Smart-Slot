import { apiHelper } from './apiHelper';

export const categoryApi = {
  list: () => apiHelper.get('/api/categories').then((r) => r.data),
};
