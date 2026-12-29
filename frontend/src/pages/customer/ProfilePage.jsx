import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useDispatch, useSelector } from 'react-redux';
import { useNavigate } from 'react-router-dom';
import { LogOut, Monitor, RefreshCw, Shield, Smartphone, UserCheck } from 'lucide-react';
import { clearAuth, logoutAllDevices, updateProfile } from '../../features/auth/authSlice';
import { authApi } from '../../api/authApi';
import FormInput from '../../components/forms/FormInput';
import Button from '../../components/common/Button';
import Badge from '../../components/common/Badge';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import ErrorBanner from '../../components/common/ErrorBanner';
import { useToast } from '../../components/common/ToastContext';
import { getRoleStyle } from '../../utils/statusStyles';
import { formatDate, formatRelativeTime } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

function isMobileDevice(session) {
  const text = `${session?.deviceLabel || ''} ${session?.userAgent || ''}`.toLowerCase();
  return /iphone|ipad|android|mobile/.test(text);
}

export default function ProfilePage() {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const toast = useToast();
  const { user } = useSelector((state) => state.auth);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);
  const [logoutAllOpen, setLogoutAllOpen] = useState(false);
  const [loggingOutAll, setLoggingOutAll] = useState(false);
  const [sessions, setSessions] = useState([]);
  const [sessionsLoading, setSessionsLoading] = useState(false);
  const [sessionsError, setSessionsError] = useState(null);
  const [revokingId, setRevokingId] = useState(null);

  const loadSessions = () => {
    setSessionsLoading(true);
    setSessionsError(null);
    authApi
      .listSessions()
      .then((data) => setSessions(Array.isArray(data) ? data : []))
      .catch((err) => setSessionsError(extractErrorMessage(err, 'Could not load active sessions.')))
      .finally(() => setSessionsLoading(false));
  };

  useEffect(() => {
    loadSessions();
  }, []);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    defaultValues: {
      fullName: user?.fullName || '',
      phone: user?.phone || '',
    },
  });

  useEffect(() => {
    reset({
      fullName: user?.fullName || '',
      phone: user?.phone || '',
    });
  }, [user, reset]);

  const onSubmit = async (values) => {
    setSaving(true);
    setError(null);
    const result = await dispatch(updateProfile(values));
    setSaving(false);
    if (updateProfile.fulfilled.match(result)) {
      toast.success('Profile updated successfully.');
    } else {
      setError(result.payload || 'Failed to update profile.');
    }
  };

  const handleLogoutAll = async () => {
    setLoggingOutAll(true);
    const result = await dispatch(logoutAllDevices());
    setLoggingOutAll(false);
    if (logoutAllDevices.fulfilled.match(result)) {
      toast.info('Signed out from all devices.');
      navigate('/login');
    } else {
      toast.error(result.payload || 'Could not sign out of all devices.');
    }
  };

  const handleRevokeSession = async (session) => {
    setRevokingId(session.id);
    try {
      await authApi.revokeSession(session.id);
      if (session.current) {
        dispatch(clearAuth());
        toast.info('Signed out from this device.');
        navigate('/login');
        return;
      }
      setSessions((prev) => prev.filter((s) => s.id !== session.id));
      toast.success(`Signed out from ${session.deviceLabel || 'device'}.`);
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not revoke this session.'));
    } finally {
      setRevokingId(null);
    }
  };

  const roleInfo = getRoleStyle(user?.role);

  return (
    <div className="mx-auto max-w-3xl px-4 py-8 sm:px-6 lg:px-8">
      <div className="mb-6">
        <h1 className="text-2xl font-extrabold text-slate-900">Account Profile</h1>
        <p className="mt-1 text-sm text-slate-500">
          Manage your personal details and active sessions.
        </p>
      </div>

      <div className="card mb-6 flex flex-wrap items-center gap-4 p-6">
        <div className="flex h-16 w-16 items-center justify-center rounded-2xl bg-brand-indigo text-2xl font-extrabold text-white">
          {user?.fullName?.charAt(0)?.toUpperCase() || 'U'}
        </div>
        <div className="flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-lg font-bold text-slate-900">{user?.fullName}</h2>
            <Badge className={roleInfo.className}>{roleInfo.label}</Badge>
          </div>
          <p className="text-sm text-slate-500">{user?.email}</p>
          {user?.createdAt && (
            <p className="mt-1 text-xs text-slate-400">
              Member since {formatDate(user.createdAt)}
            </p>
          )}
        </div>
      </div>

      <div className="card p-6">
        <h3 className="mb-4 flex items-center gap-2 text-base font-bold text-slate-900">
          <UserCheck className="h-4 w-4 text-brand-violet" /> Personal Details
        </h3>
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          <ErrorBanner message={error} onDismiss={() => setError(null)} />
          <FormInput label="Email address" value={user?.email || ''} disabled />
          <FormInput
            label="Full name"
            required
            error={errors.fullName?.message}
            {...register('fullName', { required: 'Full name is required' })}
          />
          <FormInput
            label="Phone number"
            placeholder="+91 98765 43210"
            error={errors.phone?.message}
            {...register('phone', {
              pattern: {
                value: /^$|^[+0-9()\-\s]{7,20}$/,
                message: 'Enter a valid phone number',
              },
            })}
          />
          <div className="flex justify-end pt-2">
            <Button type="submit" loading={saving}>
              Save Changes
            </Button>
          </div>
        </form>
      </div>

      <div className="card mt-6 border-rose-100 p-6">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <h3 className="flex items-center gap-2 text-base font-bold text-slate-900">
              <Shield className="h-4 w-4 text-rose-500" /> Security &amp; Active Sessions
            </h3>
            <p className="mt-1 text-sm text-slate-500">
              See every device currently logged into your account and sign out any session remotely.
            </p>
          </div>
          <Button
            variant="secondary"
            size="sm"
            icon={RefreshCw}
            loading={sessionsLoading}
            onClick={loadSessions}
          >
            Refresh
          </Button>
        </div>

        <ErrorBanner message={sessionsError} onRetry={loadSessions} className="mt-4" />

        <div className="mt-4 space-y-2.5">
          {sessionsLoading && sessions.length === 0 ? (
            <div className="space-y-2">
              <div className="h-16 w-full animate-pulse rounded-xl bg-slate-100" />
              <div className="h-16 w-full animate-pulse rounded-xl bg-slate-100" />
            </div>
          ) : sessions.length === 0 ? (
            <p className="rounded-xl border border-dashed border-slate-200 bg-slate-50 px-4 py-5 text-center text-xs text-slate-500">
              No active sessions found.
            </p>
          ) : (
            sessions.map((session) => {
              const Icon = isMobileDevice(session) ? Smartphone : Monitor;
              return (
                <div
                  key={session.id}
                  className={`flex flex-wrap items-center justify-between gap-3 rounded-xl border p-3.5 ${
                    session.current
                      ? 'border-teal-200 bg-teal-50/40 dark:border-teal-800/60 dark:bg-teal-950/25'
                      : 'border-slate-200 bg-slate-50/70 dark:border-slate-700/70 dark:bg-slate-800/60'
                  }`}
                >
                  <div className="flex min-w-0 items-start gap-3">
                    <div
                      className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-lg ${
                        session.current
                          ? 'bg-brand-teal/15 text-brand-teal-dark dark:text-teal-300'
                          : 'bg-indigo-50 text-brand-indigo dark:bg-indigo-950/60 dark:text-indigo-300'
                      }`}
                    >
                      <Icon className="h-4 w-4" />
                    </div>
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="text-sm font-bold text-slate-900 dark:text-slate-100">
                          {session.deviceLabel || 'Unknown device'}
                        </p>
                        {session.current && (
                          <Badge className="border-teal-200 bg-teal-50 text-teal-700 dark:border-teal-700/60 dark:bg-teal-950/60 dark:text-teal-200">
                            This device
                          </Badge>
                        )}
                      </div>
                      <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
                        {session.ipAddress ? `IP: ${session.ipAddress} · ` : ''}
                        Last active {formatRelativeTime(session.lastUsedAt || session.createdAt)} ·
                        Signed in {formatDate(session.createdAt)}
                      </p>
                    </div>
                  </div>
                  <Button
                    variant="secondary"
                    size="sm"
                    icon={LogOut}
                    loading={revokingId === session.id}
                    onClick={() => handleRevokeSession(session)}
                  >
                    {session.current ? 'Sign out' : 'Revoke'}
                  </Button>
                </div>
              );
            })
          )}
        </div>

        <div className="mt-5 border-t border-slate-100 pt-4">
          <Button
            variant="danger"
            icon={LogOut}
            onClick={() => setLogoutAllOpen(true)}
          >
            Sign Out of All Devices
          </Button>
        </div>
      </div>

      <ConfirmDialog
        isOpen={logoutAllOpen}
        onClose={() => setLogoutAllOpen(false)}
        onConfirm={handleLogoutAll}
        title="Sign out everywhere?"
        message="You will be signed out of all active sessions on every device, including this one."
        confirmLabel="Sign Out All"
        loading={loggingOutAll}
      />
    </div>
  );
}
