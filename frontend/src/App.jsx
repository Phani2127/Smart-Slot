import React, { useEffect } from 'react';
import { BrowserRouter } from 'react-router-dom';
import { useDispatch, useSelector } from 'react-redux';
import AppRoutes from './routes/AppRoutes';
import { ToastProvider } from './components/common/ToastContext';
import { ThemeProvider } from './components/common/ThemeContext';
import ChatWidget from './components/common/ChatWidget';
import { fetchCurrentUser } from './features/auth/authSlice';
import { fetchFavouriteIds } from './features/favourites/favouritesSlice';

function SessionInitializer({ children }) {
  const dispatch = useDispatch();
  const { isAuthenticated, user } = useSelector((state) => state.auth);

  useEffect(() => {
    // Browser automatically attaches HttpOnly auth cookies to restore session
    dispatch(fetchCurrentUser());
  }, [dispatch]);

  useEffect(() => {
    if (isAuthenticated && user?.role === 'CUSTOMER') {
      dispatch(fetchFavouriteIds());
    }
  }, [dispatch, isAuthenticated, user?.role]);

  return children;
}

export default function App() {
  return (
    <ThemeProvider>
      <BrowserRouter>
        <ToastProvider>
          <SessionInitializer>
            <AppRoutes />
            <ChatWidget />
          </SessionInitializer>
        </ToastProvider>
      </BrowserRouter>
    </ThemeProvider>
  );
}
