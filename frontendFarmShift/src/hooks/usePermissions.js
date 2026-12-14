import { useAuth } from '../context/AuthContext';
import { PERMISSION_DEFAULTS } from '../utils/permissionDefaults';
export function usePermissions() {
  const auth = useAuth();
  const role = auth?.user?.role;
  const can = (key, legacyDefault) => {
    if (role === 'ROLE_FARM_OWNER') return true;
    if (auth?.permissions != null) return auth.permissions[key] === true;
    return legacyDefault ?? (PERMISSION_DEFAULTS[key]?.includes(role) ?? false);
  };
  return { can, refreshPermissions: auth?.refreshPermissions, dynamic: auth?.permissions != null };
}
