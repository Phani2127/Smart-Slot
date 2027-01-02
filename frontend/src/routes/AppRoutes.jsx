import React, { Suspense, lazy } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import ProtectedRoute from './ProtectedRoute';
import Spinner from '../components/common/Spinner';

// Layouts (kept eager so navigation chrome renders instantaneously)
import PublicCustomerLayout from '../components/layout/PublicCustomerLayout';
import OwnerLayout from '../components/layout/OwnerLayout';
import AdminLayout from '../components/layout/AdminLayout';

// Lazy-loaded Auth pages
const LoginPage = lazy(() => import('../pages/auth/LoginPage'));
const RegisterPage = lazy(() => import('../pages/auth/RegisterPage'));
const ForgotPasswordPage = lazy(() => import('../pages/auth/ForgotPasswordPage'));
const ResetPasswordPage = lazy(() => import('../pages/auth/ResetPasswordPage'));

// Lazy-loaded Public & Customer pages
const DiscoveryPage = lazy(() => import('../pages/customer/DiscoveryPage'));
const ShopDetailPage = lazy(() => import('../pages/customer/ShopDetailPage'));
const CustomerAppointmentsPage = lazy(() => import('../pages/customer/CustomerAppointmentsPage'));
const FavouritesPage = lazy(() => import('../pages/customer/FavouritesPage'));
const ProfilePage = lazy(() => import('../pages/customer/ProfilePage'));
const NotificationsPage = lazy(() => import('../pages/customer/NotificationsPage'));
const HelpGuidePage = lazy(() => import('../pages/common/HelpGuidePage'));
const CheckInPage = lazy(() => import('../pages/customer/CheckInPage'));
const StaffPortalPage = lazy(() => import('../pages/staff/StaffPortalPage'));
const PublicReceiptPage = lazy(() => import('../pages/common/PublicReceiptPage'));

// Lazy-loaded Owner pages
const OwnerDashboardPage = lazy(() => import('../pages/owner/OwnerDashboardPage'));
const OwnerShopsPage = lazy(() => import('../pages/owner/OwnerShopsPage'));
const OwnerServicesPage = lazy(() => import('../pages/owner/OwnerServicesPage'));
const OwnerEmployeesPage = lazy(() => import('../pages/owner/OwnerEmployeesPage'));
const OwnerAvailabilityPage = lazy(() => import('../pages/owner/OwnerAvailabilityPage'));
const OwnerAppointmentsPage = lazy(() => import('../pages/owner/OwnerAppointmentsPage'));
const OwnerReceiptsPage = lazy(() => import('../pages/owner/OwnerReceiptsPage'));
const OwnerReviewsPage = lazy(() => import('../pages/owner/OwnerReviewsPage'));

// Lazy-loaded Admin pages
const AdminDashboardPage = lazy(() => import('../pages/admin/AdminDashboardPage'));
const AdminAssistantPage = lazy(() => import('../pages/admin/AdminAssistantPage'));
const AdminShopsPage = lazy(() => import('../pages/admin/AdminShopsPage'));
const AdminShopDetailPage = lazy(() => import('../pages/admin/AdminShopDetailPage'));
const AdminUsersPage = lazy(() => import('../pages/admin/AdminUsersPage'));
const AdminAppointmentsPage = lazy(() => import('../pages/admin/AdminAppointmentsPage'));
const AdminComplaintsPage = lazy(() => import('../pages/admin/AdminComplaintsPage'));
const AdminCategoriesPage = lazy(() => import('../pages/admin/AdminCategoriesPage'));
const AdminSettingsPage = lazy(() => import('../pages/admin/AdminSettingsPage'));

function PageLoader() {
  return (
    <div className="flex min-h-[45vh] items-center justify-center">
      <Spinner size="lg" />
    </div>
  );
}

export default function AppRoutes() {
  return (
    <Suspense fallback={<PageLoader />}>
      <Routes>
        {/* Auth Routes */}
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/staff/:token" element={<StaffPortalPage />} />
        <Route path="/receipt/:shareToken" element={<PublicReceiptPage />} />

        {/* Public & Customer Layout Routes */}
        <Route element={<PublicCustomerLayout />}>
          <Route path="/" element={<DiscoveryPage />} />
          <Route path="/shops/:id" element={<ShopDetailPage />} />
          <Route path="/check-in/:token" element={<CheckInPage />} />
          <Route path="/help" element={<HelpGuidePage />} />
          <Route
            path="/appointments"
            element={
              <ProtectedRoute allowedRoles={['CUSTOMER']}>
                <CustomerAppointmentsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/favourites"
            element={
              <ProtectedRoute allowedRoles={['CUSTOMER']}>
                <FavouritesPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/profile"
            element={
              <ProtectedRoute allowedRoles={['CUSTOMER', 'SHOP_OWNER', 'ADMIN']}>
                <ProfilePage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/notifications"
            element={
              <ProtectedRoute allowedRoles={['CUSTOMER', 'SHOP_OWNER', 'ADMIN']}>
                <NotificationsPage />
              </ProtectedRoute>
            }
          />
        </Route>

        {/* Shop Owner Portal Routes */}
        <Route
          path="/owner"
          element={
            <ProtectedRoute allowedRoles={['SHOP_OWNER']}>
              <OwnerLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<OwnerDashboardPage />} />
          <Route path="shops" element={<OwnerShopsPage />} />
          <Route path="services" element={<OwnerServicesPage />} />
          <Route path="employees" element={<OwnerEmployeesPage />} />
          <Route path="availability" element={<OwnerAvailabilityPage />} />
          <Route path="appointments" element={<OwnerAppointmentsPage />} />
          <Route path="receipts" element={<OwnerReceiptsPage />} />
          <Route path="reviews" element={<OwnerReviewsPage />} />
          <Route path="profile" element={<ProfilePage />} />
          <Route path="notifications" element={<NotificationsPage />} />
          <Route path="help" element={<HelpGuidePage />} />
        </Route>

        {/* Admin Console Routes */}
        <Route
          path="/admin"
          element={
            <ProtectedRoute allowedRoles={['ADMIN']}>
              <AdminLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<AdminDashboardPage />} />
          <Route path="assistant" element={<AdminAssistantPage />} />
          <Route path="shops" element={<AdminShopsPage />} />
          <Route path="shops/:id" element={<AdminShopDetailPage />} />
          <Route path="users" element={<AdminUsersPage />} />
          <Route path="appointments" element={<AdminAppointmentsPage />} />
          <Route path="complaints" element={<AdminComplaintsPage />} />
          <Route path="categories" element={<AdminCategoriesPage />} />
          <Route path="settings" element={<AdminSettingsPage />} />
          <Route path="notifications" element={<NotificationsPage />} />
          <Route path="help" element={<HelpGuidePage />} />
        </Route>

        {/* Fallback */}
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Suspense>
  );
}
