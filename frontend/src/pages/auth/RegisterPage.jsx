import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useDispatch, useSelector } from 'react-redux';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { MailCheck, RefreshCw, Store, User } from 'lucide-react';
import AuthLayout from '../../components/layout/AuthLayout';
import FormInput from '../../components/forms/FormInput';
import Button from '../../components/common/Button';
import ErrorBanner from '../../components/common/ErrorBanner';
import DevOtpBanner from '../../components/common/DevOtpBanner';
import { clearAuthError, registerUser, setCurrentUser } from '../../features/auth/authSlice';
import { authApi } from '../../api/authApi';
import { extractErrorMessage } from '../../utils/errorUtils';
import { useToast } from '../../components/common/ToastContext';

export default function RegisterPage() {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const toast = useToast();
  const [searchParams] = useSearchParams();
  const { loading, error } = useSelector((state) => state.auth);

  const initialRole = searchParams.get('role') === 'SHOP_OWNER' ? 'SHOP_OWNER' : 'CUSTOMER';

  // Inline email verification state shown right after registration
  const [pendingUser, setPendingUser] = useState(null);
  const [devOtp, setDevOtp] = useState(null);
  const [otpCode, setOtpCode] = useState('');
  const [verifying, setVerifying] = useState(false);
  const [resending, setResending] = useState(false);
  const [verifyError, setVerifyError] = useState(null);
  const [verifyInfo, setVerifyInfo] = useState(null);

  const {
    register,
    handleSubmit,
    watch,
    setValue,
    formState: { errors },
  } = useForm({
    defaultValues: {
      fullName: '',
      email: '',
      phone: '',
      password: '',
      confirmPassword: '',
      role: initialRole,
    },
  });

  const selectedRole = watch('role');
  const passwordValue = watch('password');

  useEffect(() => {
    dispatch(clearAuthError());
  }, [dispatch]);

  const finishAndRedirect = (user) => {
    const role = user?.role || pendingUser?.role;
    navigate(role === 'SHOP_OWNER' ? '/owner/shops' : '/', { replace: true });
  };

  const onSubmit = async ({ confirmPassword: _, ...payload }) => {
    const result = await dispatch(registerUser(payload));
    if (registerUser.fulfilled.match(result)) {
      const user = result.payload.user;
      if (user && user.emailVerified === false) {
        setPendingUser(user);
        setDevOtp(result.payload.devVerificationOtp || null);
        setVerifyInfo(`We sent a 6-digit verification code to ${user.email}.`);
        return;
      }
      finishAndRedirect(user);
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    const clean = otpCode.replace(/\D/g, '');
    if (clean.length !== 6) {
      setVerifyError('Please enter the 6-digit verification code.');
      return;
    }
    setVerifying(true);
    setVerifyError(null);
    try {
      const updatedUser = await authApi.verifyEmail(clean);
      dispatch(setCurrentUser(updatedUser));
      toast.success('Email verified! Welcome to SmartSlot.');
      finishAndRedirect(updatedUser);
    } catch (err) {
      setVerifyError(extractErrorMessage(err, 'Invalid or expired verification code.'));
    } finally {
      setVerifying(false);
    }
  };

  const handleResendOtp = async () => {
    setResending(true);
    setVerifyError(null);
    try {
      const res = await authApi.resendVerificationOtp();
      if (res.emailVerified) {
        toast.success('Your email is already verified.');
        finishAndRedirect(pendingUser);
        return;
      }
      setDevOtp(res.devOtp || null);
      setVerifyInfo(res.message || 'A new verification code has been sent.');
      toast.success('New OTP sent!');
    } catch (err) {
      setVerifyError(extractErrorMessage(err, 'Please wait before requesting another OTP.'));
    } finally {
      setResending(false);
    }
  };

  if (pendingUser) {
    return (
      <AuthLayout
        title="Verify your email"
        subtitle={`Enter the 6-digit code sent to ${pendingUser.email}`}
        footer={
          <button
            type="button"
            onClick={() => finishAndRedirect(pendingUser)}
            className="font-semibold text-brand-violet hover:text-brand-indigo"
          >
            Skip for now & continue →
          </button>
        }
      >
        <div className="space-y-4">
          <div className="flex items-start gap-2.5 rounded-xl border border-teal-200 bg-teal-50 p-3.5 text-sm text-teal-900 dark:border-teal-500/30 dark:bg-teal-950/35 dark:text-teal-100">
            <MailCheck className="mt-0.5 h-5 w-5 shrink-0 text-brand-teal" />
            <p>{verifyInfo || `Account created for ${pendingUser.email}.`}</p>
          </div>

          <DevOtpBanner
            otp={devOtp}
            label="Email Verification OTP"
            onUse={(code) => setOtpCode(code)}
          />

          <ErrorBanner message={verifyError} onDismiss={() => setVerifyError(null)} />

          <form onSubmit={handleVerifyOtp} className="space-y-4">
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wide text-slate-600 dark:text-slate-300">
                6-digit verification code
              </label>
              <input
                type="text"
                inputMode="numeric"
                maxLength={6}
                autoFocus
                value={otpCode}
                onChange={(e) => setOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                placeholder="000000"
                className="input-field py-3 text-center font-mono text-2xl font-bold tracking-[0.4em]"
              />
            </div>

            <Button type="submit" className="w-full" size="lg" loading={verifying}>
              Verify Email & Continue
            </Button>

            <Button
              type="button"
              variant="secondary"
              className="w-full"
              icon={RefreshCw}
              loading={resending}
              onClick={handleResendOtp}
            >
              Resend Verification OTP
            </Button>
          </form>
        </div>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout
      title="Create your account"
      subtitle="Join SmartSlot to book appointments or grow your shop."
      footer={
        <>
          Already have an account?{' '}
          <Link to="/login" className="font-semibold text-brand-violet hover:text-brand-indigo">
            Sign in
          </Link>
        </>
      }
    >
      <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
        <ErrorBanner message={error} onDismiss={() => dispatch(clearAuthError())} />

        <div>
          <label className="mb-2 block text-sm font-medium text-slate-700">Account type</label>
          <div className="grid grid-cols-2 gap-3">
            <button
              type="button"
              onClick={() => setValue('role', 'CUSTOMER')}
              className={`flex items-center justify-center gap-2 rounded-xl border-2 px-3 py-2.5 text-sm font-semibold transition ${
                selectedRole === 'CUSTOMER'
                  ? 'border-brand-violet bg-indigo-50 text-brand-indigo'
                  : 'border-brand-border bg-white text-slate-600 hover:bg-slate-50'
              }`}
            >
              <User className="h-4 w-4" />
              Customer
            </button>
            <button
              type="button"
              onClick={() => setValue('role', 'SHOP_OWNER')}
              className={`flex items-center justify-center gap-2 rounded-xl border-2 px-3 py-2.5 text-sm font-semibold transition ${
                selectedRole === 'SHOP_OWNER'
                  ? 'border-brand-violet bg-indigo-50 text-brand-indigo'
                  : 'border-brand-border bg-white text-slate-600 hover:bg-slate-50'
              }`}
            >
              <Store className="h-4 w-4" />
              Shop Owner
            </button>
          </div>
          <input type="hidden" {...register('role', { required: true })} />
        </div>

        <FormInput
          label="Full name"
          placeholder="Your full name"
          required
          error={errors.fullName?.message}
          {...register('fullName', {
            required: 'Full name is required',
            maxLength: { value: 120, message: 'Must not exceed 120 characters' },
          })}
        />

        <FormInput
          label="Email address"
          type="email"
          autoComplete="email"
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

        <FormInput
          label="Phone number"
          type="tel"
          placeholder="+91 98765 43210"
          error={errors.phone?.message}
          {...register('phone', {
            pattern: {
              value: /^$|^[+0-9()\-\s]{7,20}$/,
              message: 'Enter a valid phone number',
            },
          })}
        />

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <FormInput
            label="Password"
            type="password"
            placeholder="Min. 8 chars"
            required
            error={errors.password?.message}
            {...register('password', {
              required: 'Password is required',
              minLength: { value: 8, message: 'At least 8 characters' },
              maxLength: { value: 72, message: 'Max 72 characters' },
            })}
          />
          <FormInput
            label="Confirm password"
            type="password"
            placeholder="Re-enter"
            required
            error={errors.confirmPassword?.message}
            {...register('confirmPassword', {
              required: 'Please confirm password',
              validate: (v) => v === passwordValue || 'Passwords do not match',
            })}
          />
        </div>

        <Button type="submit" className="w-full" size="lg" loading={loading}>
          {selectedRole === 'SHOP_OWNER' ? 'Create Shop Owner Account' : 'Create Account'}
        </Button>
      </form>
    </AuthLayout>
  );
}
