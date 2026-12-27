import React, { createContext, useContext, useEffect, useState } from 'react';
import { api } from '../api/client';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [dbStatus, setDbStatus] = useState('CHECKING');

  useEffect(() => {
    let mounted = true;

    async function bootstrap() {
      try {
        const h = await api.health();
        if (mounted) {
          setDbStatus(h.ok ? 'CONNECTED' : 'UNAVAILABLE');
        }
      } catch {
        if (mounted) setDbStatus('UNAVAILABLE');
      }

      try {
        const res = await api.get('/auth/me');
        if (mounted && res?.data) {
          setUser(res.data);
        }
      } catch {
        if (mounted) setUser(null);
      } finally {
        if (mounted) setLoading(false);
      }
    }

    bootstrap();
    return () => {
      mounted = false;
    };
  }, []);

  const login = async (email, password) => {
    const res = await api.post('/auth/login', { email, password });
    setUser(res.data);
    setDbStatus('CONNECTED');
    return res.data;
  };

  const register = async (payload) => {
    const res = await api.post('/auth/register', payload);
    setUser(res.data);
    setDbStatus('CONNECTED');
    return res.data;
  };

  const logout = async () => {
    try {
      await api.post('/auth/logout', {});
    } finally {
      setUser(null);
    }
  };

  const refreshUser = (nextUser) => {
    if (nextUser) setUser(nextUser);
  };

  const isAdmin = user?.role === 'ADMIN';
  const isTechnician = user?.role === 'TECHNICIAN';
  const isEmployee = user?.role === 'EMPLOYEE';
  const isStaff = isAdmin || isTechnician;

  return (
    <AuthContext.Provider
      value={{
        user,
        loading,
        dbStatus,
        login,
        register,
        logout,
        refreshUser,
        isAdmin,
        isTechnician,
        isEmployee,
        isStaff,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
