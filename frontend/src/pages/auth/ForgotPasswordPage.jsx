import React, { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link } from 'react-router-dom';
import { CheckCircle2, KeyRound } from 'lucide-react';
import AuthLayout from '../../components/layout/AuthLayout';
import FormInput from '../../components/forms/FormInput';
import Button from '../../components/common/Button';
import ErrorBanner from '../../components/common/ErrorBanner';
import DevOtpBanner from '../../components/common/DevOtpBanner';
import { authApi } from '../../api/authApi';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function ForgotPasswordPage() {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [submitted, setSubmitted] = useState(false);
  const [submittedEmail, setSubmittedEmail] = useState('');
  const [message, setMessage] = useState('');
  const [devOtp, setDevOtp] = useState(null);

  // Inline OTP password reset state
  const [otp, setOtp] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [resetting, setResetting] = useState(false);
  const [resetError, setResetError] = useState(null);
  const [resetSuccess, setResetSuccess] = useState(false);

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({ defaultValues: { email: '' } });

  const onSubmit = async ({ email }) => {
    setLoading(true);
    setError(null);
    try {
      const res = await authApi.forgotPassword(email);
      setSubmittedEmail(email.trim());
      setMessage(
        res?.message ||
          "If an account exists for that email address, we've sent a password reset code and link."
      );
      setDevOtp(res?.devOtp || null);
      setSubmitted(true);
    } catch (err) {
      setError(extractErrorMessage(err, 'Could not process request.'));
    } finally {
      setLoading(false);
    }
  };

  const handleResetWithOtp = async (e) => {
    e.preventDefault();
    const cleanOtp = otp.replace(/\D/g, '');
    if (cleanOtp.length !== 6) {
      setResetError('Enter the 6-digit OTP.');
      return;
    }
    if (newPassword.length < 8) {
      setResetError('New password must be at least 8 characters.');
      return;
    }
    if (newPassword !== confirmPassword) {
      setResetError('Passwords do not match.');
      return;
    }
    setResetting(true);
    setResetError(null);
    try {
      await authApi.resetPassword({
        email: submittedEmail,
        otp: cleanOtp,
        newPassword,
      });
      setResetSuccess(true);
    } catch (err) {
      setResetError(extractErrorMessage(err, 'Invalid or expired reset OTP.'));
    } finally {
      setResetting(false);
    }
  };

  return (
    <AuthLayout
      title={resetSuccess ? 'Password updated' : 'Forgot your password?'}
      subtitle={
        resetSuccess
          ? 'Your account is secured with your new password.'
          : "Enter your registered email and we'll send you a 6-digit OTP and reset link."
      }
      footer={
        <Link to="/login" className="font-semibold text-brand-violet hover:text-brand-indigo">
          ← Back to sign in
        </Link>
      }
    >
      {resetSuccess ? (
        <div className="rounded-xl border border-teal-200 bg-teal-50 p-5 text-center dark:border-teal-500/30 dark:bg-teal-950/35">
          <CheckCircle2 className="mx-auto h-10 w-10 text-brand-teal" />
          <h3 className="mt-3 text-base font-bold text-slate-900 dark:text-white">
            Password reset complete
          </h3>
          <p className="mt-1.5 text-sm text-slate-600 dark:text-slate-300">
            All previous sessions have been signed out for your security.
          </p>
          <Link to="/login" className="btn-primary mt-5 inline-flex">
            Sign in with new password
          </Link>
        </div>
      ) : submitted ? (
        <div className="space-y-4">
          <div className="rounded-xl border border-teal-200 bg-teal-50 p-4 text-center dark:border-teal-500/30 dark:bg-teal-950/35">
            <CheckCircle2 className="mx-auto h-8 w-8 text-brand-teal" />
            <h3 className="mt-2 text-sm font-bold text-slate-900 dark:text-white">
              Check your inbox
            </h3>
            <p className="mt-1 text-xs text-slate-600 dark:text-slate-300">{message}</p>
          </div>

          <DevOtpBanner
            otp={devOtp}
            label="Password Reset OTP"
            onUse={(code) => setOtp(code)}
          />

          <form onSubmit={handleResetWithOtp} className="space-y-3 rounded-xl border border-brand-border bg-white/60 p-4 dark:bg-slate-900/40">
            <div className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-slate-600 dark:text-slate-300">
              <KeyRound className="h-3.5 w-3.5 text-brand-violet" />
              Reset using 6-digit OTP
            </div>

            <ErrorBanner message={resetError} onDismiss={() => setResetError(null)} />

            <div>
              <label className="mb-1 block text-xs font-medium text-slate-600 dark:text-slate-300">
                6-digit OTP
              </label>
              <input
                type="text"
                inputMode="numeric"
                maxLength={6}
                value={otp}
                onChange={(e) => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
                placeholder="000000"
                className="input-field py-2.5 text-center font-mono text-xl font-bold tracking-[0.35em]"
              />
            </div>

            <FormInput
              label="New password"
              type="password"
              placeholder="Min. 8 characters"
              required
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
            />

            <FormInput
              label="Confirm new password"
              type="password"
              placeholder="Re-enter password"
              required
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
            />

            <Button type="submit" className="w-full" size="lg" loading={resetting}>
              Verify OTP & Reset Password
            </Button>
          </form>

          <p className="text-center text-xs text-slate-500">
            Have a reset link token instead?{' '}
            <Link
              to={`/reset-password?email=${encodeURIComponent(submittedEmail)}`}
              className="font-semibold text-brand-violet hover:underline"
            >
              Open reset page
            </Link>
          </p>
        </div>
      ) : (
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
          <ErrorBanner message={error} onDismiss={() => setError(null)} />
          <FormInput
            label="Email address"
            type="email"
            placeholder="you@example.com"
            required
            error={errors.email?.message}
            {...register('email', {
              required: 'Email is required',
              pattern: {
                value: /^[^\s@]+@[^\s@]+\.[^\s@]+$/,
                message: 'Enter a valid email address',
              },
            })}
          />
          <Button type="submit" className="w-full" size="lg" loading={loading}>
            Send Reset OTP & Link
          </Button>
        </form>
      )}
    </AuthLayout>
  );
}
