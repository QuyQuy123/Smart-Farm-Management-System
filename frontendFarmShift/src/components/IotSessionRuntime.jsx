import { useEffect } from 'react';
import { usePermissions } from '../hooks/usePermissions';
import { useAuth } from '../context/AuthContext';
import { startIotSession, stopIotSession } from '../services/iotSession';

export function IotSessionRuntime() {
  const { user } = useAuth();
  const account = user?.email;
  const { can } = usePermissions();
  const enabled = can('iot.view');
  useEffect(() => {
    if (!account || !enabled) { stopIotSession(); return; }
    startIotSession();
    return stopIotSession;
  }, [account, enabled]);
  return null;
}
