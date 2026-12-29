import { configureStore } from '@reduxjs/toolkit';
import authReducer, { clearAuth, setAuthFromRefresh } from '../features/auth/authSlice';
import shopsReducer, { clearOwnerShops } from '../features/shops/shopsSlice';
import appointmentsReducer, { clearAppointments } from '../features/appointments/appointmentsSlice';
import notificationsReducer, {
  clearNotifications,
} from '../features/notifications/notificationsSlice';
import favouritesReducer, { clearFavourites } from '../features/favourites/favouritesSlice';
import { registerAuthCallbacks } from '../api/axiosInstance';

export const store = configureStore({
  reducer: {
    auth: authReducer,
    shops: shopsReducer,
    appointments: appointmentsReducer,
    notifications: notificationsReducer,
    favourites: favouritesReducer,
  },
});

registerAuthCallbacks({
  onRefresh: (data) => store.dispatch(setAuthFromRefresh(data)),
  onClear: () => {
    store.dispatch(clearAuth());
    store.dispatch(clearOwnerShops());
    store.dispatch(clearAppointments());
    store.dispatch(clearNotifications());
    store.dispatch(clearFavourites());
  },
});
