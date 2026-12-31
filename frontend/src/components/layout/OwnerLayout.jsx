import React, { useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useDispatch, useSelector } from 'react-redux';
import {
  CalendarCheck2,
  Clock,
  ExternalLink,
  LayoutDashboard,
  LogOut,
  Menu,
  MessageSquareText,
  Briefcase,
  Receipt,
  Store,
  User,
  Users,
  X,
} from 'lucide-react';
import NotificationBell from './NotificationBell';
import HelpButton from './HelpButton';
import ThemeToggle from './ThemeToggle';
import { useTheme } from '../common/ThemeContext';
import { logoutUser } from '../../features/auth/authSlice';
import {
  fetchOwnerShops,
  setSelectedOwnerShopId,
} from '../../features/shops/shopsSlice';
import { getApprovalStatus } from '../../utils/statusStyles';

const OWNER_NAV = [
  { to: '/owner', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/owner/shops', label: 'My Shops', icon: Store },
  { to: '/owner/services', label: 'Services', icon: Briefcase },
  { to: '/owner/employees', label: 'Staff', icon: Users },
  { to: '/owner/availability', label: 'Availability', icon: Clock },
  { to: '/owner/appointments', label: 'Appointments', icon: CalendarCheck2 },
  { to: '/owner/receipts', label: 'Receipts', icon: Receipt },
  { to: '/owner/reviews', label: 'Reviews', icon: MessageSquareText },
  { to: '/owner/profile', label: 'Profile', icon: User },
];

export default function OwnerLayout() {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const { user } = useSelector((state) => state.auth);
  const { isDark } = useTheme();
  const { ownerShops, selectedOwnerShopId } = useSelector((state) => state.shops);
  const [sidebarOpen, setSidebarOpen] = useState(false);

  useEffect(() => {
    dispatch(fetchOwnerShops());
  }, [dispatch]);

  const activeShop =
    ownerShops.find((s) => s.id === selectedOwnerShopId) || ownerShops[0] || null;

  const handleLogout = async () => {
    await dispatch(logoutUser());
    navigate('/login');
  };

  const navClass = ({ isActive }) =>
    `flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition ${
      isActive
        ? 'bg-brand-violet text-white shadow-sm'
        : 'text-slate-600 hover:bg-indigo-50/70 hover:text-brand-indigo'
    }`;

  const renderSidebarContent = () => (
    <div className="flex h-full flex-col">
      <div className="flex h-16 items-center justify-between border-b border-brand-border px-5">
        <Link to="/owner" className="flex items-center gap-2">
          <img
            src={isDark ? '/brand/smartslot-logo-horizontal-dark.svg' : '/brand/smartslot-logo-horizontal.svg'}
            alt="SmartSlot"
            className="h-8 w-auto"
          />
        </Link>
        <button
          type="button"
          onClick={() => setSidebarOpen(false)}
          className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 lg:hidden"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      {/* Multi-shop Switcher */}
      <div className="border-b border-brand-border p-4">
        <label className="mb-1.5 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
          Active Shop
        </label>
        {ownerShops.length > 0 ? (
          <>
            <select
              value={activeShop?.id || ''}
              onChange={(e) => dispatch(setSelectedOwnerShopId(e.target.value))}
              className="input-field py-2 text-sm font-medium"
            >
              {ownerShops.map((shop) => (
                <option key={shop.id} value={shop.id}>
                  {shop.name}
                </option>
              ))}
            </select>
            {activeShop && (
              <div className="mt-2 flex items-center justify-between">
                <span
                  className={`inline-flex rounded-full border px-2 py-0.5 text-[11px] font-medium ${getApprovalStatus(activeShop.approvalStatus).className}`}
                >
                  {getApprovalStatus(activeShop.approvalStatus).label}
                </span>
                <span className="truncate text-[11px] text-slate-400">{activeShop.city}</span>
              </div>
            )}
          </>
        ) : (
          <Link
            to="/owner/shops"
            onClick={() => setSidebarOpen(false)}
            className="block rounded-lg border border-dashed border-brand-violet/40 bg-indigo-50/50 px-3 py-2 text-center text-xs font-semibold text-brand-violet hover:bg-indigo-50"
          >
            + Create your first shop
          </Link>
        )}
      </div>

      <nav className="flex-1 space-y-1 overflow-y-auto px-3 py-4">
        {OWNER_NAV.map((item) => {
          const Icon = item.icon;
          return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              onClick={() => setSidebarOpen(false)}
              className={navClass}
            >
              <Icon className="h-4 w-4 shrink-0" />
              {item.label}
            </NavLink>
          );
        })}
      </nav>

      <div className="border-t border-brand-border p-3">
        <Link
          to="/"
          className="mb-1 flex items-center gap-2 rounded-lg px-3 py-2 text-xs font-medium text-slate-500 hover:bg-slate-100 hover:text-slate-800"
        >
          <ExternalLink className="h-3.5 w-3.5" /> Public Marketplace
        </Link>
        <div className="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-2">
          <div className="min-w-0">
            <p className="truncate text-xs font-semibold text-slate-800">{user?.fullName}</p>
            <p className="truncate text-[11px] text-slate-500">Shop Owner</p>
          </div>
          <button
            type="button"
            onClick={handleLogout}
            className="rounded-md p-1.5 text-slate-500 hover:bg-white hover:text-rose-600"
            title="Sign out"
          >
            <LogOut className="h-4 w-4" />
          </button>
        </div>
      </div>
    </div>
  );

  return (
    <div className="flex min-h-screen bg-brand-canvas">
      {/* Desktop sidebar */}
      <aside className="hidden w-64 shrink-0 border-r border-brand-border bg-white lg:sticky lg:top-0 lg:block lg:h-screen">
        {renderSidebarContent()}
      </aside>

      {/* Mobile drawer */}
      {sidebarOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div
            className="fixed inset-0 bg-slate-900/50"
            onClick={() => setSidebarOpen(false)}
          />
          <aside className="relative z-10 h-full w-64 bg-white shadow-2xl">
            {renderSidebarContent()}
          </aside>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between gap-2 border-b border-brand-border bg-white/95 px-3 backdrop-blur sm:px-6">
          <div className="flex min-w-0 items-center gap-2 sm:gap-3">
            <button
              type="button"
              onClick={() => setSidebarOpen(true)}
              className="shrink-0 rounded-lg p-2 text-slate-600 hover:bg-slate-100 lg:hidden"
              aria-label="Open menu"
            >
              <Menu className="h-5 w-5" />
            </button>
            <span className="truncate text-sm font-semibold text-brand-indigo">
              {activeShop ? activeShop.name : 'Owner Portal'}
            </span>
          </div>
          <div className="flex shrink-0 items-center gap-1.5 sm:gap-2">
            <div className="flex items-center gap-0.5 sm:gap-1">
              <ThemeToggle />
              <HelpButton to="/owner/help" />
              <NotificationBell viewAllPath="/owner/notifications" />
            </div>
            <Link
              to="/owner/profile"
              title="Open profile & active sessions"
              aria-label="Open profile"
              className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-brand-indigo text-xs font-bold text-white transition hover:bg-brand-violet hover:ring-2 hover:ring-brand-violet/30"
            >
              {user?.fullName?.charAt(0)?.toUpperCase() || 'O'}
            </Link>
          </div>
        </header>

        <main className="mx-auto w-full max-w-7xl flex-1 p-4 sm:p-6 lg:p-8">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
