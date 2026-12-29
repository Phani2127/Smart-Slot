import React, { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { useDispatch, useSelector } from 'react-redux';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { Store, User } from 'lucide-react';
import AuthLayout from '../../components/layout/AuthLayout';
import FormInput from '../../components/forms/FormInput';
import Button from '../../components/common/Button';
import ErrorBanner from '../../components/common/ErrorBanner';
import { clearAuthError, registerUser } from '../../features/auth/authSlice';

export default function RegisterPage() {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { loading, error } = useSelector((state) => state.auth);

  const initialRole = searchParams.get('role') === 'SHOP_OWNER' ? 'SHOP_OWNER' : 'CUSTOMER';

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

  const onSubmit = async ({ confirmPassword: _, ...payload }) => {
    const result = await dispatch(registerUser(payload));
    if (registerUser.fulfilled.match(result)) {
      const role = result.payload.user?.role;
      navigate(role === 'SHOP_OWNER' ? '/owner/shops' : '/', { replace: true });
    }
  };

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
