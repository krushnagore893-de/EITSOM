import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { StatusBadge } from '../components/StatusBadge';
import { formatDate, getInitials } from '../utils/format';

export function ProfilePage({ onToast }) {
  const { refreshUser } = useAuth();
  const [profile, setProfile] = useState(null);
  const [loading, setLoading] = useState(true);
  const [form, setForm] = useState({ fullName: '', phone: '', jobTitle: '', officeLocation: '' });
  const [pwd, setPwd] = useState({ currentPassword: '', newPassword: '', confirmPassword: '' });
  const [savingProfile, setSavingProfile] = useState(false);
  const [savingPwd, setSavingPwd] = useState(false);

  useEffect(() => {
    api.get('/profile')
      .then((res) => {
        setProfile(res.data);
        setForm({
          fullName: res.data.fullName || '',
          phone: res.data.phone || '',
          jobTitle: res.data.jobTitle || '',
          officeLocation: res.data.officeLocation || '',
        });
      })
      .catch((err) => onToast(err.message, 'error'))
      .finally(() => setLoading(false));
  }, []);

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    setSavingProfile(true);
    try {
      const res = await api.put('/profile', form);
      setProfile((prev) => ({ ...prev, ...res.data }));
      refreshUser(res.data);
      onToast('Profile updated successfully', 'success');
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSavingProfile(false);
    }
  };

  const handleSavePassword = async (e) => {
    e.preventDefault();
    if (pwd.newPassword !== pwd.confirmPassword) {
      onToast('New password and confirmation do not match', 'error');
      return;
    }
    setSavingPwd(true);
    try {
      const res = await api.post('/profile/password', {
        currentPassword: pwd.currentPassword,
        newPassword: pwd.newPassword,
      });
      setPwd({ currentPassword: '', newPassword: '', confirmPassword: '' });
      onToast(res.message || 'Password updated', 'success');
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSavingPwd(false);
    }
  };

  if (loading) {
    return <div className="spinner-center"><div className="spinner" /> Loading profile...</div>;
  }

  return (
    <div className="grid-2">
      <div className="card">
        <div className="card-header"><h3 className="card-title">My Profile</h3></div>
        <div className="card-body">
          <div className="profile-header">
            <div className="avatar lg">{getInitials(profile?.fullName)}</div>
            <div>
              <h3 style={{ margin: '0 0 4px', fontSize: 18 }}>{profile?.fullName}</h3>
              <div style={{ color: 'var(--text-secondary)', fontSize: 13.5, marginBottom: 6 }}>
                {profile?.email}
              </div>
              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                <StatusBadge value={profile?.role} />
                {profile?.employeeCode && <span className="badge gray mono">{profile.employeeCode}</span>}
              </div>
            </div>
          </div>

          <form onSubmit={handleSaveProfile}>
            <div className="form-group">
              <label className="form-label">Full Name *</label>
              <input className="input" required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} />
            </div>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Phone</label>
                <input className="input" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Job Title / Designation</label>
                <input className="input" value={form.jobTitle} onChange={(e) => setForm({ ...form, jobTitle: e.target.value })} />
              </div>
              <div className="form-group full">
                <label className="form-label">Office Location</label>
                <input className="input" value={form.officeLocation} onChange={(e) => setForm({ ...form, officeLocation: e.target.value })} />
              </div>
            </div>
            <button type="submit" className="btn btn-primary" disabled={savingProfile}>
              {savingProfile ? 'Saving...' : 'Save Profile Changes'}
            </button>
          </form>
        </div>
      </div>

      <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
        <div className="card">
          <div className="card-header"><h3 className="card-title">Account Summary</h3></div>
          <div className="card-body" style={{ display: 'grid', gap: 10, fontSize: 13.5 }}>
            <div><strong>Department:</strong> {profile?.departmentName || '—'}</div>
            <div><strong>Employment Status:</strong> <StatusBadge value={profile?.employmentStatus || 'ACTIVE'} /></div>
            <div><strong>Hire Date:</strong> {formatDate(profile?.hireDate)}</div>
            <div><strong>Assigned Assets:</strong> {profile?.assignedAssetCount ?? 0}</div>
            <div><strong>Tickets Submitted:</strong> {profile?.ticketCount ?? 0}</div>
          </div>
        </div>

        <div className="card">
          <div className="card-header"><h3 className="card-title">Change Password</h3></div>
          <div className="card-body">
            <form onSubmit={handleSavePassword}>
              <div className="form-group">
                <label className="form-label">Current Password *</label>
                <input className="input" type="password" required value={pwd.currentPassword} onChange={(e) => setPwd({ ...pwd, currentPassword: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">New Password (min 8 chars) *</label>
                <input className="input" type="password" required minLength={8} value={pwd.newPassword} onChange={(e) => setPwd({ ...pwd, newPassword: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Confirm New Password *</label>
                <input className="input" type="password" required minLength={8} value={pwd.confirmPassword} onChange={(e) => setPwd({ ...pwd, confirmPassword: e.target.value })} />
              </div>
              <button type="submit" className="btn btn-primary" disabled={savingPwd}>
                {savingPwd ? 'Updating...' : 'Update Password'}
              </button>
            </form>
          </div>
        </div>
      </div>
    </div>
  );
}
