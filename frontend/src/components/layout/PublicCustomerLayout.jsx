import React, { useState } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useDispatch, useSelector } from 'react-redux';
import {
  Calendar,
  Heart,
  HelpCircle,
  LayoutDashboard,
  LogOut,
  Menu,
  ShieldCheck,
  Store,
  User,
  X,
} from 'lucide-react';
import NotificationBell from './NotificationBell';
import HelpButton from './HelpButton';
import ThemeToggle from './ThemeToggle';
import { useTheme } from '../common/ThemeContext';
import { logoutUser } from '../../features/auth/authSlice';

export default function PublicCustomerLayout() {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const { user, isAuthenticated } = useSelector((state) => state.auth);
  const favouriteCount = useSelector((state) => state.favourites.ids.length);
  const { isDark } = useTheme();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const handleLogout = async () => {
    await dispatch(logoutUser());
    setMobileMenuOpen(false);
    navigate('/');
  };

  const navLinkClass = ({ isActive }) =>
    `rounded-lg px-3 py-2 text-sm font-medium transition ${
      isActive
        ? 'bg-indigo-50 text-brand-violet'
        : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
    }`;

  return (
    <div className="flex min-h-screen flex-col bg-brand-canvas">
      <header className="sticky top-0 z-30 border-b border-brand-border bg-white/95 backdrop-blur">
        <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
          <div className="flex items-center gap-8">
            <Link to="/" className="flex shrink-0 items-center">
              <img
                src={isDark ? '/brand/smartslot-logo-horizontal-dark.svg' : '/brand/smartslot-logo-horizontal.svg'}
                alt="SmartSlot"
                className="h-9 w-auto"
              />
            </Link>
            <nav className="hidden items-center gap-1 md:flex">
              <NavLink to="/" end className={navLinkClass}>
                Discover
              </NavLink>
              {isAuthenticated && user?.role === 'CUSTOMER' && (
                <>
                  <NavLink to="/appointments" className={navLinkClass}>
                    My Appointments
                  </NavLink>
                  <NavLink to="/favourites" className={navLinkClass}>
                    <span className="inline-flex items-center gap-1.5">
                      <Heart className="h-3.5 w-3.5 text-rose-500" />
                      Saved
                      {favouriteCount > 0 && (
                        <span className="rounded-full bg-rose-50 px-1.5 py-0.5 text-[10px] font-bold text-rose-600">
                          {favouriteCount}
                        </span>
                      )}
                    </span>
                  </NavLink>
                </>
              )}
              {isAuthenticated && user?.role === 'SHOP_OWNER' && (
                <NavLink to="/owner" className={navLinkClass}>
                  <span className="inline-flex items-center gap-1.5">
                    <Store className="h-4 w-4" /> Owner Portal
                  </span>
                </NavLink>
              )}
              {isAuthenticated && user?.role === 'ADMIN' && (
                <NavLink to="/admin" className={navLinkClass}>
                  <span className="inline-flex items-center gap-1.5">
                    <ShieldCheck className="h-4 w-4" /> Admin Console
                  </span>
                </NavLink>
              )}
            </nav>
          </div>

          <div className="hidden items-center gap-3 md:flex">
            {isAuthenticated ? (
              <>
                <div className="flex items-center gap-1">
                  <ThemeToggle />
                  <HelpButton to="/help" />
                  <NotificationBell viewAllPath="/notifications" />
                </div>
                <Link
                  to="/profile"
                  className="inline-flex items-center gap-2 rounded-lg border border-brand-border bg-white px-3 py-1.5 text-sm font-medium text-slate-700 transition hover:bg-slate-50"
                >
                  <span className="flex h-6 w-6 items-center justify-center rounded-full bg-brand-indigo text-xs font-bold text-white">
                    {user?.fullName?.charAt(0)?.toUpperCase() || 'U'}
                  </span>
                  <span className="max-w-[140px] truncate">{user?.fullName || 'Account'}</span>
                </Link>
                <button
                  type="button"
                  onClick={handleLogout}
                  className="rounded-lg p-2 text-slate-500 transition hover:bg-slate-100 hover:text-rose-600"
                  title="Sign out"
                >
                  <LogOut className="h-4 w-4" />
                </button>
              </>
            ) : (
              <>
                <div className="flex items-center gap-1">
                  <ThemeToggle />
                  <HelpButton to="/help" />
                </div>
                <Link
                  to="/login"
                  className="rounded-lg px-3.5 py-2 text-sm font-semibold text-slate-700 transition hover:bg-slate-100"
                >
                  Sign in
                </Link>
                <Link to="/register" className="btn-primary py-2">
                  Get Started
                </Link>
              </>
            )}
          </div>

          <div className="flex items-center gap-1 md:hidden">
            <ThemeToggle />
            <HelpButton to="/help" />
            {isAuthenticated && <NotificationBell viewAllPath="/notifications" />}
            <button
              type="button"
              onClick={() => setMobileMenuOpen((prev) => !prev)}
              className="rounded-lg p-2 text-slate-600 hover:bg-slate-100"
              aria-label="Toggle menu"
            >
              {mobileMenuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
            </button>
          </div>
        </div>

        {mobileMenuOpen && (
          <div className="border-t border-brand-border bg-white px-4 py-3 md:hidden">
            <div className="flex flex-col gap-1">
              <Link
                to="/"
                onClick={() => setMobileMenuOpen(false)}
                className="flex items-center gap-2 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                <LayoutDashboard className="h-4 w-4 text-brand-violet" /> Discover Shops
              </Link>
              <Link
                to="/help"
                onClick={() => setMobileMenuOpen(false)}
                className="flex items-center gap-2 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                <HelpCircle className="h-4 w-4 text-brand-violet" /> Help Guide
              </Link>
              {isAuthenticated ? (
                <>
                  {user?.role === 'CUSTOMER' && (
                    <>
                      <Link
                        to="/appointments"
                        onClick={() => setMobileMenuOpen(false)}
                        className="flex items-center gap-2 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
                      >
                        <Calendar className="h-4 w-4 text-brand-violet" /> My Appointments
                      </Link>
                      <Link
                        to="/favourites"
                        onClick={() => setMobileMenuOpen(false)}
                        className="flex items-center gap-2 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
                      >
                        <Heart className="h-4 w-4 text-rose-500" /> Saved Shops
                        {favouriteCount > 0 && (
                          <span className="ml-auto rounded-full bg-rose-50 px-2 py-0.5 text-[10px] font-bold text-rose-600">
                            {favouriteCount}
                          </span>
                        )}
                      </Link>
                    </>
                  )}
                  {user?.role === 'SHOP_OWNER' && (
                    <Link
                      to="/owner"
                      onClick={() => setMobileMenuOpen(false)}
                      className="flex items-center gap-2 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
                    >
                      <Store className="h-4 w-4 text-brand-violet" /> Owner Portal
                    </Link>
                  )}
                  {user?.role === 'ADMIN' && (
                    <Link
                      to="/admin"
                      onClick={() => setMobileMenuOpen(false)}
                      className="flex items-center gap-2 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
                    >
                      <ShieldCheck className="h-4 w-4 text-brand-violet" /> Admin Console
                    </Link>
                  )}
                  <Link
                    to="/profile"
                    onClick={() => setMobileMenuOpen(false)}
                    className="flex items-center gap-2 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
                  >
                    <User className="h-4 w-4 text-brand-violet" /> Profile
                  </Link>
                  <button
                    type="button"
                    onClick={handleLogout}
                    className="flex items-center gap-2 rounded-lg px-3 py-2.5 text-left text-sm font-medium text-rose-600 hover:bg-rose-50"
                  >
                    <LogOut className="h-4 w-4" /> Sign out
                  </button>
                </>
              ) : (
                <div className="mt-2 flex gap-2 border-t border-brand-border pt-3">
                  <Link
                    to="/login"
                    onClick={() => setMobileMenuOpen(false)}
                    className="btn-secondary flex-1"
                  >
                    Sign in
                  </Link>
                  <Link
                    to="/register"
                    onClick={() => setMobileMenuOpen(false)}
                    className="btn-primary flex-1"
                  >
                    Sign up
                  </Link>
                </div>
              )}
            </div>
          </div>
        )}
      </header>

      <main className="flex-1">
        <Outlet />
      </main>

      <footer className="mt-16 border-t border-brand-border bg-white">
        <div className="mx-auto flex max-w-7xl flex-col items-center justify-between gap-4 px-4 py-8 sm:flex-row sm:px-6 lg:px-8">
          <div className="flex items-center gap-3 text-center sm:text-left">
            <img src="/brand/smartslot-icon.svg" alt="SmartSlot" className="h-7 w-7 shrink-0" />
            <span className="text-xs font-medium text-slate-500 sm:text-sm">
              © {new Date().getFullYear()} SmartSlot. Real-time local appointment booking. Built by Phaneendra Guduru.
            </span>
          </div>
          <div className="flex shrink-0 items-center gap-5 whitespace-nowrap text-sm text-slate-500">
            <Link to="/" className="hover:text-brand-violet">
              Discover
            </Link>
            <Link to="/register?role=SHOP_OWNER" className="hover:text-brand-violet">
              List Your Shop
            </Link>
          </div>
        </div>
      </footer>
    </div>
  );
}
