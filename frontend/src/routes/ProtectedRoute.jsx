import React from 'react';
import { useSelector } from 'react-redux';
import { Navigate, useLocation } from 'react-router-dom';
import Spinner from '../components/common/Spinner';

export default function ProtectedRoute({ allowedRoles, children }) {
  const location = useLocation();
  const { isAuthenticated, user, initializing } = useSelector((state) => state.auth);

  if (initializing) {
    return <Spinner fullPage label="Restoring your session..." />;
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  if (allowedRoles && allowedRoles.length > 0 && !allowedRoles.includes(user?.role)) {
    const homeByRole = {
      CUSTOMER: '/',
      SHOP_OWNER: '/owner',
      ADMIN: '/admin',
    };
    return <Navigate to={homeByRole[user?.role] || '/'} replace />;
  }

  return children;
}
