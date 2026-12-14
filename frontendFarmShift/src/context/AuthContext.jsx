import React, { createContext, useContext, useState, useEffect, useCallback, useRef } from 'react';
import { getMyPermissions } from '../services/rolePermissionService';
import { jwtDecode } from 'jwt-decode';
import { getProfile } from '../services/userService';
import { getAuthToken, setAuthToken, clearAuthToken } from '../utils/authStorage';
import { dataCache } from '../services/dataCache';
import { realtimeSocket } from '../services/realtimeSocket';
import { clearAiChatStorage } from '../utils/aiChatStorage';

const AuthContext = createContext(null);
const IS_DEMO_ALLOWED = !import.meta.env.PROD;

const getInitialUser = () => {
  const token = getAuthToken();
  if (token) {
    try {
      const decoded = jwtDecode(token);
      if (decoded.exp && decoded.exp * 1000 >= Date.now()) {
        const role = decoded.roles && decoded.roles.length > 0 ? decoded.roles[0] : null;
        return { email: decoded.sub || decoded.email, role };
      } else {
        clearAuthToken();
        dataCache.clearAll();
        clearAiChatStorage();
        sessionStorage.removeItem('demo_mode');
        return null;
      }
    } catch {
      clearAuthToken();
      dataCache.clearAll();
      clearAiChatStorage();
      sessionStorage.removeItem('demo_mode');
      return null;
    }
  }

  if (!IS_DEMO_ALLOWED) {
    sessionStorage.removeItem('demo_mode');
    return null;
  }

  const isDemo = sessionStorage.getItem('demo_mode');
  if (isDemo) {
    return {
      name: 'Admin FarmShift',
      fullName: 'Admin FarmShift',
      email: 'admin@farmshift.local',
      phone: '0988 123 456',
      role: 'ROLE_FARM_OWNER',
      address: 'Xã Tân Dân, Huyện Sóc Sơn, Hà Nội'
    };
  }

  return null;
};

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(getInitialUser);
  const [loading, setLoading] = useState(() => Boolean(getAuthToken()));
  const [activeToken, setActiveToken] = useState(getAuthToken);

  const [permissionPolicy, setPermissionPolicy] = useState(null);
  const permissionSnapshot = useRef(null);
  const permissionRequest = useRef(0);
  const refreshPermissions = useCallback(async () => {
    const token = getAuthToken();
    if (!token) return;
    const request = ++permissionRequest.current;
    try {
      const policy = await getMyPermissions();
      if (!policy?.permissions || !policy.role) throw new Error('Invalid permission response');
      if (getAuthToken() !== token || request !== permissionRequest.current) return;
      const previous = permissionSnapshot.current;
      if (previous && (previous.role !== policy.role || previous.version !== policy.version)) {
        dataCache.clearAll();
        clearAiChatStorage();
      }
      permissionSnapshot.current = policy;
      setPermissionPolicy({ ...policy, token });
      setUser(previousUser => previousUser ? { ...previousUser, role: policy.role } : previousUser);
    } catch {
      if (getAuthToken() === token && request === permissionRequest.current) {
        dataCache.clearAll();
        clearAiChatStorage();
        permissionSnapshot.current = null;
        setPermissionPolicy({ token, permissions: {}, role: '', version: null });
      }
    }
  }, []);
  useEffect(() => {
    setPermissionPolicy(null);
    if (!activeToken) return undefined;
    refreshPermissions();
    const interval = window.setInterval(refreshPermissions, 30000);
    window.addEventListener('focus', refreshPermissions);
    window.addEventListener('farmshift:permissions-refresh', refreshPermissions);
    return () => { window.clearInterval(interval); window.removeEventListener('focus', refreshPermissions); window.removeEventListener('farmshift:permissions-refresh', refreshPermissions); };
  }, [activeToken, refreshPermissions]);

  const logout = useCallback(() => {
    realtimeSocket.disconnect(true);
    clearAuthToken();
    dataCache.clearAll();
    clearAiChatStorage();
    sessionStorage.removeItem('demo_mode');
    localStorage.removeItem('farmshift_alerts');
    localStorage.removeItem('farmshift_unread_alerts');
    window.dispatchEvent(new CustomEvent('farmshift:auth-changed'));
    setUser(null);
    setActiveToken(null);
    setLoading(false);
  }, []);

  useEffect(() => {
    const syncSession = (event) => {
      if (event.storageArea !== localStorage || (event.key !== 'token' && event.key !== null)) return;
      dataCache.clearAll();
      clearAiChatStorage();
      const nextUser = getInitialUser();
      setUser(nextUser);
      setActiveToken(getAuthToken());
      setLoading(Boolean(nextUser && getAuthToken()));
    };
    window.addEventListener('storage', syncSession);
    return () => window.removeEventListener('storage', syncSession);
  }, []);

  useEffect(() => {
    let isMounted = true;
    let safetyTimer;
    const token = getAuthToken();

    if (token) {
      realtimeSocket.connect(token);
      // Safety timeout: đảm bảo màn hình loading không bị treo vĩnh viễn nếu backend chưa bật
      safetyTimer = setTimeout(() => {
        if (isMounted) setLoading(false);
      }, 2500);

      // Fetch full user profile from backend
      getProfile({ skipCache: true })
        .then(profile => {
          if (isMounted && profile && getAuthToken() === token) {
            setUser(prev => ({
              ...prev,
              name: profile.fullName || 'Admin',
              fullName: profile.fullName || 'Admin',
              avatarUrl: profile.avatarUrl,
              phone: profile.phone || '',
              citizenId: profile.citizenId || '',
              address: profile.address || '',
              dateOfBirth: profile.dateOfBirth || '',
              role: profile.role || (prev && prev.role)
            }));
          }
        })
        .catch(err => {
          console.warn("Backend profile fetch warning (using cached user):", err.message);
        })
        .finally(() => {
          clearTimeout(safetyTimer);
          if (isMounted) setLoading(false);
        });
    }

    const handleUnauthorized = () => {
      logout();
    };
    window.addEventListener('unauthorized', handleUnauthorized);

    return () => {
      isMounted = false;
      clearTimeout(safetyTimer);
      window.removeEventListener('unauthorized', handleUnauthorized);
      realtimeSocket.disconnect(false);
    };
  }, [activeToken, logout]);

  const login = async (token, email, role) => {
    dataCache.clearAll();
    clearAiChatStorage();
    localStorage.removeItem('farmshift_alerts');
    localStorage.removeItem('farmshift_unread_alerts');
    setAuthToken(token);
    sessionStorage.removeItem('demo_mode');
    setUser({ email, role });
    window.dispatchEvent(new CustomEvent('farmshift:auth-changed'));

    setLoading(true);
    setActiveToken(token);
  };

  const loginDemo = (role = 'ROLE_FARM_OWNER', name = 'Admin FarmShift', email = 'admin@farmshift.local') => {
    if (!IS_DEMO_ALLOWED) return;
    dataCache.clearAll();
    clearAiChatStorage();
    sessionStorage.setItem('demo_mode', 'true');
    setUser({
      name,
      fullName: name,
      email,
      role,
      phone: '0988 123 456',
      address: 'Xã Tân Dân, Huyện Sóc Sơn, Hà Nội'
    });
  };


  const updateUser = useCallback((updates) => {
    setUser((prev) => ({ ...prev, ...updates }));
  }, []);

  return (
    <AuthContext.Provider value={{ user, loading: loading || Boolean(activeToken && permissionPolicy?.token !== activeToken), permissions: activeToken ? (permissionPolicy?.token === activeToken ? permissionPolicy.permissions : {}) : null, refreshPermissions, login, loginDemo, logout, updateUser }}>
      <React.Fragment key={permissionPolicy ? `${permissionPolicy.role}:${permissionPolicy.version}` : 'pending'}>{children}</React.Fragment>
    </AuthContext.Provider>
  );
};

export const useAuth = () => useContext(AuthContext);
export const useFarmShift = useAuth;
export const useFarmgo = useAuth;
export const FarmShiftContext = AuthContext;
export const FarmgoContext = AuthContext;
