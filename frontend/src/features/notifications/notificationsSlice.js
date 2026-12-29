import { createAsyncThunk, createSlice } from '@reduxjs/toolkit';
import { notificationApi } from '../../api/notificationApi';
import { extractErrorMessage } from '../../utils/errorUtils';

export const fetchUnreadCount = createAsyncThunk(
  'notifications/fetchUnreadCount',
  async (_, { rejectWithValue }) => {
    try {
      const data = await notificationApi.unreadCount();
      if (typeof data === 'number') return data;
      return data?.unreadCount ?? data?.count ?? 0;
    } catch (err) {
      return rejectWithValue(extractErrorMessage(err));
    }
  }
);

export const fetchNotifications = createAsyncThunk(
  'notifications/fetchList',
  async (params = { page: 0, size: 20 }, { rejectWithValue }) => {
    try {
      return await notificationApi.list(params);
    } catch (err) {
      return rejectWithValue(extractErrorMessage(err, 'Failed to load notifications.'));
    }
  }
);

export const markNotificationRead = createAsyncThunk(
  'notifications/markRead',
  async (id, { rejectWithValue }) => {
    try {
      await notificationApi.markRead(id);
      return id;
    } catch (err) {
      return rejectWithValue(extractErrorMessage(err));
    }
  }
);

export const markAllNotificationsRead = createAsyncThunk(
  'notifications/markAllRead',
  async (_, { rejectWithValue }) => {
    try {
      await notificationApi.markAllRead();
      return true;
    } catch (err) {
      return rejectWithValue(extractErrorMessage(err));
    }
  }
);

const notificationsSlice = createSlice({
  name: 'notifications',
  initialState: {
    items: [],
    unreadCount: 0,
    page: 0,
    totalElements: 0,
    totalPages: 0,
    loading: false,
    error: null,
  },
  reducers: {
    addRealtimeNotification(state, action) {
      const incoming = action.payload;
      if (!incoming?.id) return;
      if (state.items.some((n) => n.id === incoming.id)) return;
      state.items = [incoming, ...state.items];
      state.totalElements += 1;
      if (!incoming.read) {
        state.unreadCount += 1;
      }
    },
    clearNotifications(state) {
      state.items = [];
      state.unreadCount = 0;
      state.page = 0;
      state.totalElements = 0;
      state.totalPages = 0;
    },
  },
  extraReducers: (builder) => {
    builder
      .addCase(fetchUnreadCount.fulfilled, (state, action) => {
        state.unreadCount = action.payload;
      })
      .addCase(fetchNotifications.pending, (state) => {
        state.loading = true;
        state.error = null;
      })
      .addCase(fetchNotifications.fulfilled, (state, action) => {
        state.loading = false;
        const payload = action.payload;
        if (Array.isArray(payload)) {
          state.items = payload;
          state.totalElements = payload.length;
          state.totalPages = 1;
          state.page = 0;
        } else {
          state.items = payload?.content || [];
          state.page = payload?.page ?? 0;
          state.totalElements = payload?.totalElements ?? 0;
          state.totalPages = payload?.totalPages ?? 0;
        }
      })
      .addCase(fetchNotifications.rejected, (state, action) => {
        state.loading = false;
        state.error = action.payload;
      })
      .addCase(markNotificationRead.fulfilled, (state, action) => {
        const target = state.items.find((n) => n.id === action.payload);
        if (target && !target.read) {
          target.read = true;
          target.readAt = new Date().toISOString();
          state.unreadCount = Math.max(0, state.unreadCount - 1);
        }
      })
      .addCase(markAllNotificationsRead.fulfilled, (state) => {
        state.items = state.items.map((n) => ({
          ...n,
          read: true,
          readAt: n.readAt || new Date().toISOString(),
        }));
        state.unreadCount = 0;
      });
  },
});

export const { addRealtimeNotification, clearNotifications } = notificationsSlice.actions;
export default notificationsSlice.reducer;
