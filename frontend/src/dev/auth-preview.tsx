import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { AuthDemo } from '../auth/AuthDemo';

// Review-only UI. No API, real credentials or server session is involved (#61).
if (import.meta.env.DEV) {
  createRoot(document.getElementById('root')!).render(
    <StrictMode><AuthDemo /></StrictMode>,
  );
}
