import React, { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useSearchParams } from 'react-router-dom';
import { CheckCircle2 } from 'lucide-react';
import AuthLayout from '../../components/layout/AuthLayout';
import FormInput from '../../components/forms/FormInput';
import Button from '../../components/common/Button';
import ErrorBanner from '../../components/common/ErrorBanner';
import { authApi } from '../../api/authApi';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function ResetPasswordPage() {
  const [searchParams] = useSearchParams();
  const initialToken = searchParams.get('token') || '';
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(false);

  const {
    register,
    handleSubmit,
    watch,
    formState: { errors },
  } = useForm({
    defaultValues: { token: initialToken, newPassword: '', confirmPassword: '' },
  });

  const newPassword = watch('newPassword');

  const onSubmit = async ({ token, newPassword: password }) => {
    setLoading(true);
    setError(null);
    try {
      await authApi.resetPassword({ token: token.trim(), newPassword: password });
      setSuccess(true);
    } catch (err) {
      setError(extractErrorMessage(err, 'Invalid or expired reset token.'));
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
        <div className="rounded-xl border border-teal-200 bg-teal-50 p-5 text-center">
          <CheckCircle2 className="mx-auto h-10 w-10 text-brand-teal" />
          <h3 className="mt-3 text-base font-bold text-slate-900">Password updated</h3>
          <p className="mt-1.5 text-sm text-slate-600">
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
            <FormInput
              label="Reset Token"
              placeholder="Paste token from email"
              required
              error={errors.token?.message}
              {...register('token', { required: 'Reset token is required' })}
            />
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
