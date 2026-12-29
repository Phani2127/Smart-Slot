import { apiHelper } from './apiHelper';

export const notificationApi = {
  list: (params) => apiHelper.get('/api/notifications', params).then((r) => r.data),
  unreadCount: () => apiHelper.get('/api/notifications/unread-count').then((r) => r.data),
  markRead: (id) => apiHelper.put(`/api/notifications/${id}/read`).then((r) => r.data),
  markAllRead: () => apiHelper.put('/api/notifications/read-all').then((r) => r.data),
};
