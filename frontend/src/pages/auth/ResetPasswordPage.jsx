import React, { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useSearchParams } from 'react-router-dom';
import { CheckCircle2, KeyRound, Link2 } from 'lucide-react';
import AuthLayout from '../../components/layout/AuthLayout';
import FormInput from '../../components/forms/FormInput';
import Button from '../../components/common/Button';
import ErrorBanner from '../../components/common/ErrorBanner';
import { authApi } from '../../api/authApi';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function ResetPasswordPage() {
  const [searchParams] = useSearchParams();
  const initialToken = searchParams.get('token') || '';
  const initialEmail = searchParams.get('email') || '';

  const [mode, setMode] = useState(initialToken ? 'token' : 'otp');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(false);

  const {
    register,
    handleSubmit,
    watch,
    formState: { errors },
  } = useForm({
    defaultValues: {
      token: initialToken,
      email: initialEmail,
      otp: '',
      newPassword: '',
      confirmPassword: '',
    },
  });

  const newPassword = watch('newPassword');

  const onSubmit = async ({ token, email, otp, newPassword: password }) => {
    setLoading(true);
    setError(null);
    try {
      const payload =
        mode === 'token'
          ? { token: token.trim(), newPassword: password }
          : { email: email.trim(), otp: otp.replace(/\D/g, ''), newPassword: password };
      await authApi.resetPassword(payload);
      setSuccess(true);
    } catch (err) {
      setError(
        extractErrorMessage(
          err,
          mode === 'token' ? 'Invalid or expired reset token.' : 'Invalid or expired reset OTP.'
        )
      );
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthLayout
      title="Set a new password"
      subtitle="Choose a strong password to protect your account."
      footer={
        <Link to="/login" className="font-semibold text-brand-violet hover:text-brand-indigo">
          ← Back to sign in
        </Link>
      }
    >
      {success ? (
        <div className="rounded-xl border border-teal-200 bg-teal-50 p-5 text-center dark:border-teal-500/30 dark:bg-teal-950/35">
          <CheckCircle2 className="mx-auto h-10 w-10 text-brand-teal" />
          <h3 className="mt-3 text-base font-bold text-slate-900 dark:text-white">
            Password updated
          </h3>
          <p className="mt-1.5 text-sm text-slate-600 dark:text-slate-300">
            Your password has been reset and all previous sessions have been signed out.
          </p>
          <Link to="/login" className="btn-primary mt-5 inline-flex">
            Sign in with new password
          </Link>
        </div>
      ) : (
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
          <ErrorBanner message={error} onDismiss={() => setError(null)} />

          {!initialToken && (
            <div className="grid grid-cols-2 gap-2 rounded-xl border border-brand-border bg-slate-50 p-1 dark:bg-slate-900/60">
              <button
                type="button"
                onClick={() => setMode('otp')}
                className={`flex items-center justify-center gap-1.5 rounded-lg px-3 py-2 text-xs font-semibold transition ${
                  mode === 'otp'
                    ? 'bg-white text-brand-indigo shadow-sm dark:bg-slate-800 dark:text-white'
                    : 'text-slate-500 hover:text-slate-700'
                }`}
              >
                <KeyRound className="h-3.5 w-3.5" />
                6-Digit OTP
              </button>
              <button
                type="button"
                onClick={() => setMode('token')}
                className={`flex items-center justify-center gap-1.5 rounded-lg px-3 py-2 text-xs font-semibold transition ${
                  mode === 'token'
                    ? 'bg-white text-brand-indigo shadow-sm dark:bg-slate-800 dark:text-white'
                    : 'text-slate-500 hover:text-slate-700'
                }`}
              >
                <Link2 className="h-3.5 w-3.5" />
                Reset Token
              </button>
            </div>
          )}

          {mode === 'token' ? (
            !initialToken && (
              <FormInput
                label="Reset Token"
                placeholder="Paste token from email"
                required
                error={errors.token?.message}
                {...register('token', {
                  validate: (v) => mode !== 'token' || Boolean(v?.trim()) || 'Reset token is required',
                })}
              />
            )
          ) : (
            <>
              <FormInput
                label="Email address"
                type="email"
                placeholder="you@example.com"
                required
                error={errors.email?.message}
                {...register('email', {
                  validate: (v) =>
                    mode !== 'otp' ||
                    /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v || '') ||
                    'Enter a valid email address',
                })}
              />
              <FormInput
                label="6-digit OTP"
                placeholder="000000"
                required
                error={errors.otp?.message}
                {...register('otp', {
                  validate: (v) =>
                    mode !== 'otp' ||
                    /^\d{6}$/.test((v || '').replace(/\D/g, '')) ||
                    'Enter the 6-digit OTP',
                })}
              />
            </>
          )}

          <FormInput
            label="New password"
            type="password"
            placeholder="Min. 8 characters"
            required
            error={errors.newPassword?.message}
            {...register('newPassword', {
              required: 'New password is required',
              minLength: { value: 8, message: 'At least 8 characters' },
            })}
          />

          <FormInput
            label="Confirm new password"
            type="password"
            placeholder="Re-enter password"
            required
            error={errors.confirmPassword?.message}
            {...register('confirmPassword', {
              required: 'Please confirm your password',
              validate: (v) => v === newPassword || 'Passwords do not match',
            })}
          />

          <Button type="submit" className="w-full" size="lg" loading={loading}>
            Reset Password
          </Button>
        </form>
      )}
    </AuthLayout>
  );
}
