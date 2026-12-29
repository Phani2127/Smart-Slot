import { apiHelper } from './apiHelper';

export const favouriteApi = {
  list: () => apiHelper.get('/api/customer/favourites').then((r) => r.data),
  listIds: () => apiHelper.get('/api/customer/favourites/ids').then((r) => r.data),
  add: (shopId) => apiHelper.post(`/api/customer/favourites/${shopId}`).then((r) => r.data),
  remove: (shopId) => apiHelper.delete(`/api/customer/favourites/${shopId}`).then((r) => r.data),
};
