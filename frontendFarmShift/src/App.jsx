// d:\Smart-Farm-Management-System\frontendFarmShift\src\App.jsx
import React from 'react';
import { BrowserRouter } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import { NotificationProvider } from './context/NotificationContext';
import { AppRouter } from './router/AppRouter';
import { IotSessionRuntime } from './components/IotSessionRuntime';
import { installVietnameseValidation } from './utils/vietnameseValidation';
import { AppErrorBoundary } from './components/AppErrorBoundary';

function App() {
  React.useEffect(() => installVietnameseValidation(), []);
  React.useEffect(() => {
    const theme = localStorage.getItem('theme') || 'system';
    const root = document.documentElement;
    if (theme === 'system') {
      const systemTheme = window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
      root.setAttribute('data-theme', systemTheme);
    } else {
      root.setAttribute('data-theme', theme);
    }
  }, []);

  return (
    <AppErrorBoundary><AuthProvider>
      <IotSessionRuntime />
      <NotificationProvider>
        <BrowserRouter>
          <AppRouter />
        </BrowserRouter>
      </NotificationProvider>
    </AuthProvider></AppErrorBoundary>
  );
}

export default App;
