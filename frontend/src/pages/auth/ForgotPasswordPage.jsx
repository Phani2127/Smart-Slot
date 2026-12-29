import React, { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link } from 'react-router-dom';
import { CheckCircle2 } from 'lucide-react';
import AuthLayout from '../../components/layout/AuthLayout';
import FormInput from '../../components/forms/FormInput';
import Button from '../../components/common/Button';
import ErrorBanner from '../../components/common/ErrorBanner';
import { authApi } from '../../api/authApi';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function ForgotPasswordPage() {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [submitted, setSubmitted] = useState(false);

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({ defaultValues: { email: '' } });

  const onSubmit = async ({ email }) => {
    setLoading(true);
    setError(null);
    try {
      await authApi.forgotPassword(email);
      setSubmitted(true);
    } catch (err) {
      setError(extractErrorMessage(err, 'Could not process request.'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthLayout
      title="Forgot your password?"
      subtitle="Enter your registered email and we'll send you a reset link."
      footer={
        <Link to="/login" className="font-semibold text-brand-violet hover:text-brand-indigo">
          ← Back to sign in
        </Link>
      }
    >
      {submitted ? (
        <div className="rounded-xl border border-teal-200 bg-teal-50 p-5 text-center">
          <CheckCircle2 className="mx-auto h-10 w-10 text-brand-teal" />
          <h3 className="mt-3 text-base font-bold text-slate-900">Check your inbox</h3>
          <p className="mt-1.5 text-sm text-slate-600">
            If an account exists for that email address, we&apos;ve sent a password reset link that
            expires in 30 minutes.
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
            Send Reset Link
          </Button>
        </form>
      )}
    </AuthLayout>
  );
}
