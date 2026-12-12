// src/services/userService.js
// User profile & settings API service connected to Spring Boot backend
import { api } from '../utils/api';
import { setAuthToken } from '../utils/authStorage';

export const getProfile = async (config = {}) => {
  const response = await api.get('/user/profile', config);
  return response.data?.data || response.data;
};

export const updateProfile = async (profileData) => {
  const response = await api.put('/user/profile', profileData);
  const profile = response.data?.data || response.data;
  if (profile.token) setAuthToken(profile.token);
  return profile;
};

export const changePassword = async (currentPassword, newPassword) => {
  const response = await api.put('/user/password', { currentPassword, newPassword });
  return response.data;
};

export const getAllUsers = async () => {
  const response = await api.get('/user/all');
  return response.data?.data || response.data;
};

