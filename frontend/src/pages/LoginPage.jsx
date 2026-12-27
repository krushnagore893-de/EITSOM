
import React, { useState } from 'react';
import { useAuth } from '../context/AuthContext';

export function LoginPage({ onToast }) {
  const { login, register, dbStatus } = useAuth();

  const [mode, setMode] = useState('login');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [form, setForm] = useState({
    fullName: '',
    email: '',
    password: '',
    confirmPassword: '',
    jobTitle: '',
    phone: '',
  });

  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const update = (key, value) => {
    setForm((prev) => ({
      ...prev,
      [key]: value,
    }));
  };

  const fillDemo = (email, password) => {
    setMode('login');
    setError('');
    setForm((prev) => ({
      ...prev,
      email,
      password,
    }));
  };

  const passwordStrength = (() => {
    const password = form.password;
    let score = 0;

    if (password.length >= 8) score++;
    if (/[A-Z]/.test(password)) score++;
    if (/[a-z]/.test(password)) score++;
    if (/[0-9]/.test(password)) score++;
    if (/[^A-Za-z0-9]/.test(password)) score++;

    return score;
  })();

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (mode === 'register') {
      if (!form.fullName.trim()) {
        setError('Please enter your full name.');
        return;
      }

      if (!form.jobTitle.trim()) {
        setError('Please enter your job title.');
        return;
      }

      if (form.phone.trim() && !/^[0-9+\-\s()]{7,20}$/.test(form.phone)) {
        setError('Please enter a valid phone number.');
        return;
      }

      if (form.password.length < 8) {
        setError('Password must contain at least 8 characters.');
        return;
      }

      if (form.password !== form.confirmPassword) {
        setError('Password and Confirm Password do not match.');
        return;
      }
    }

    setSubmitting(true);

    try {
      if (mode === 'login') {
        await login(form.email, form.password);

        onToast?.('Welcome back to EITSOM', 'success');
      } else {
        await register({
          fullName: form.fullName,
          email: form.email,
          password: form.password,
          jobTitle: form.jobTitle,
          phone: form.phone,
        });

        onToast?.('Account created and signed in', 'success');
      }
    } catch (err) {
      setError(err.message || 'Authentication failed. Please try again.');
    } finally {
      setSubmitting(false);
    }
  };

  const switchMode = (nextMode) => {
    setMode(nextMode);
    setError('');
    setShowPassword(false);
    setShowConfirmPassword(false);
  };

  return (
    <main className="auth-page">
      {/* LEFT SIDE */}
      <section className="auth-hero">
        <div className="auth-brand">
          <div className="auth-brand-icon">
            <span>E</span>
          </div>

          <div>
            <h1>EITSOM</h1>
            <span>IT SERVICE MANAGEMENT</span>
          </div>
        </div>

        <div className="auth-hero-content">
          <div className="auth-eyebrow">
            <span className="auth-eyebrow-dot"></span>
            ENTERPRISE IT OPERATIONS
          </div>

          <h2>
            Unified IT Operations,
            <span> Built for Reliability.</span>
          </h2>

          <p>
            Manage incidents, service requests, assets and IT operations
            from one centralized platform. Improve team productivity
            and deliver better IT services.
          </p>

          <div className="auth-features">
            <div className="auth-feature-item">
              <span className="auth-feature-number">01</span>
              <div>
                <h3>Incident Management</h3>
                <p>Track and resolve IT issues efficiently.</p>
              </div>
            </div>

            <div className="auth-feature-item">
              <span className="auth-feature-number">02</span>
              <div>
                <h3>Asset Management</h3>
                <p>Monitor and manage IT assets.</p>
              </div>
            </div>

            <div className="auth-feature-item">
              <span className="auth-feature-number">03</span>
              <div>
                <h3>Team Collaboration</h3>
                <p>Connect employees and technicians.</p>
              </div>
            </div>

            <div className="auth-feature-item">
              <span className="auth-feature-number">04</span>
              <div>
                <h3>Reports & Analytics</h3>
                <p>Make decisions with useful insights.</p>
              </div>
            </div>
          </div>
        </div>

        <div className="auth-hero-footer">
          <span>SECURE IT SERVICE MANAGEMENT</span>
          <span>© 2026 EITSOM</span>
        </div>
      </section>

      {/* RIGHT SIDE */}
      <section className="auth-form-side">
        <div className="auth-card">
          <div className="auth-mobile-brand">
            <div className="auth-brand-icon">
              <span>E</span>
            </div>
            <div>
              <h2>EITSOM</h2>
              <span>IT SERVICE MANAGEMENT</span>
            </div>
          </div>

          <div className="auth-card-top">
            <div className="auth-card-tag">
              {mode === 'login' ? 'WELCOME BACK' : 'GET STARTED'}
            </div>

            <h2>
              {mode === 'login'
                ? 'Sign in to your account'
                : 'Create your account'}
            </h2>

            <p>
              {mode === 'login'
                ? 'Enter your credentials to access your workspace.'
                : 'Join your organization and manage IT services.'}
            </p>
          </div>

          <form onSubmit={handleSubmit}>
            {mode === 'register' && (
              <>
                <div className="form-group">
                  <label className="form-label" htmlFor="fullName">
                    Full Name <span>*</span>
                  </label>

                  <input
                    id="fullName"
                    className="input"
                    type="text"
                    placeholder="Enter your full name"
                    value={form.fullName}
                    onChange={(e) => update('fullName', e.target.value)}
                    autoComplete="name"
                    required
                  />
                </div>

                <div className="form-group">
                  <label className="form-label" htmlFor="jobTitle">
                    Job Title <span>*</span>
                  </label>

                  <input
                    id="jobTitle"
                    className="input"
                    type="text"
                    placeholder="e.g. IT Support Engineer"
                    value={form.jobTitle}
                    onChange={(e) => update('jobTitle', e.target.value)}
                    required
                  />
                </div>

                <div className="form-group">
                  <label className="form-label" htmlFor="phone">
                    Phone Number
                  </label>

                  <input
                    id="phone"
                    className="input"
                    type="tel"
                    placeholder="Enter your phone number"
                    value={form.phone}
                    onChange={(e) => update('phone', e.target.value)}
                    autoComplete="tel"
                  />
                </div>
              </>
            )}

            <div className="form-group">
              <label className="form-label" htmlFor="email">
                Work Email <span>*</span>
              </label>

              <input
                id="email"
                className="input"
                type="email"
                placeholder="name@company.com"
                value={form.email}
                onChange={(e) => update('email', e.target.value)}
                autoComplete="email"
                required
              />
            </div>

            <div className="form-group">
              <label className="form-label" htmlFor="password">
                Password <span>*</span>
              </label>

              <div className="auth-password-wrapper">
                <input
                  id="password"
                  className="input"
                  type={showPassword ? 'text' : 'password'}
                  placeholder="Enter your password"
                  value={form.password}
                  onChange={(e) => update('password', e.target.value)}
                  autoComplete={
                    mode === 'login' ? 'current-password' : 'new-password'
                  }
                  required
                />

                <button
                  type="button"
                  className="auth-password-toggle"
                  onClick={() => setShowPassword(!showPassword)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                >
                  {showPassword ? 'Hide' : 'Show'}
                </button>
              </div>

              {mode === 'register' && form.password.length > 0 && (
                <div className="auth-password-strength">
                  <div className="auth-strength-bars">
                    {[1, 2, 3, 4, 5].map((item) => (
                      <span
                        key={item}
                        className={
                          item <= passwordStrength
                            ? `active strength-${passwordStrength}`
                            : ''
                        }
                      ></span>
                    ))}
                  </div>

                  <small>
                    {passwordStrength <= 2
                      ? 'Weak password'
                      : passwordStrength <= 4
                        ? 'Good password'
                        : 'Strong password'}
                  </small>
                </div>
              )}
            </div>

            {mode === 'register' && (
              <div className="form-group">
                <label className="form-label" htmlFor="confirmPassword">
                  Confirm Password <span>*</span>
                </label>

                <div className="auth-password-wrapper">
                  <input
                    id="confirmPassword"
                    className="input"
                    type={showConfirmPassword ? 'text' : 'password'}
                    placeholder="Re-enter your password"
                    value={form.confirmPassword}
                    onChange={(e) =>
                      update('confirmPassword', e.target.value)
                    }
                    autoComplete="new-password"
                    required
                  />

                  <button
                    type="button"
                    className="auth-password-toggle"
                    onClick={() =>
                      setShowConfirmPassword(!showConfirmPassword)
                    }
                    aria-label={
                      showConfirmPassword
                        ? 'Hide confirm password'
                        : 'Show confirm password'
                    }
                  >
                    {showConfirmPassword ? 'Hide' : 'Show'}
                  </button>
                </div>
              </div>
            )}

            {error && (
              <div className="auth-error" role="alert">
                <span>!</span>
                {error}
              </div>
            )}

            <button
              type="submit"
              className="btn btn-primary auth-submit"
              disabled={submitting}
            >
              {submitting
                ? 'Please wait...'
                : mode === 'login'
                  ? 'Sign In'
                  : 'Create Account'}

              {!submitting && <span className="auth-submit-arrow">→</span>}
            </button>
          </form>

          {mode === 'login' && (
            <div className="auth-demo-section">
              <div className="auth-divider">
                <span>DEMO ACCESS</span>
              </div>

              <p>Try the platform with demo credentials</p>

              <div className="demo-pills">
                <button
                  type="button"
                  className="demo-pill"
                  onClick={() =>
                    fillDemo('admin@eitsom.com', 'Admin@123')
                  }
                >
                  Admin
                </button>

                <button
                  type="button"
                  className="demo-pill"
                  onClick={() =>
                    fillDemo('employee@eitsom.com', 'Employee@123')
                  }
                >
                  Employee
                </button>

                <button
                  type="button"
                  className="demo-pill"
                  onClick={() =>
                    fillDemo('technician@eitsom.com', 'Tech@123')
                  }
                >
                  Technician
                </button>
              </div>
            </div>
          )}

          <div className="auth-switch">
            {mode === 'login' ? (
              <>
                Don't have an account?
                <button
                  type="button"
                  onClick={() => switchMode('register')}
                >
                  Create an account
                </button>
              </>
            ) : (
              <>
                Already have an account?
                <button
                  type="button"
                  onClick={() => switchMode('login')}
                >
                  Sign in
                </button>
              </>
            )}
          </div>

          <div className="auth-security-note">
            <span>🔒</span>
            Your information is protected and securely managed.
          </div>
        </div>

        <div className="auth-page-footer">
          EITSOM · Enterprise IT Service Management System
        </div>
      </section>
    </main>
  );
}
