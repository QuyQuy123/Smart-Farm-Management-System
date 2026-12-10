import { api } from '../utils/api';
export const getMyPermissions = async () => (await api.get('/role-permissions/me', { skipCache: true })).data.data;
export const getRolePermissions = async () => (await api.get('/role-permissions', { skipCache: true })).data.data;
export const saveRolePermissions = async (role, policy) => (await api.put(`/role-permissions/${role}`, policy)).data.data;
export const getPermissionHistory = async () => (await api.get('/role-permissions/history', { skipCache: true })).data.data;
