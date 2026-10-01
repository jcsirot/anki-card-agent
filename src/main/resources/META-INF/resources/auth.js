import { isAuthExpiredResponse, redirectToLogin } from './api-client.js';

export function getInitials(email) {
    const localPart = (email ?? '').split('@', 1)[0].trim();
    const parts = localPart.split(/[._+-]+/).filter(Boolean);
    const letters = parts.length > 1
        ? parts.slice(0, 2).map(part => Array.from(part)[0]).join('')
        : Array.from(parts[0] ?? '').slice(0, 2).join('');
    return letters.toLocaleUpperCase() || '?';
}

export function isSecurePictureUrl(picture) {
    if (typeof picture !== 'string' || !picture.trim()) return false;
    try {
        return new URL(picture).protocol === 'https:';
    } catch {
        return false;
    }
}

export function setUserAvatar(email, picture) {
    const image = document.getElementById('user-avatar');
    const initials = document.getElementById('user-avatar-initials');
    initials.textContent = getInitials(email);
    image.classList.add('hidden');
    initials.classList.remove('hidden');
    image.onload = null;
    image.onerror = null;
    image.removeAttribute('src');

    if (!isSecurePictureUrl(picture)) return;

    image.onload = () => {
        image.classList.remove('hidden');
        initials.classList.add('hidden');
    };
    image.onerror = () => {
        image.classList.add('hidden');
        initials.classList.remove('hidden');
        image.removeAttribute('src');
    };
    image.src = picture;
}

/**
 * Checks authentication state and updates the auth bar.
 * If not authenticated or forbidden, redirects to '/' (index.html handles login).
 * Returns the authenticated email on success, or null if redirecting.
 */
export async function checkAuth() {
    const res = await fetch('/api/auth/me', { redirect: 'manual' });

    if (isAuthExpiredResponse(res)) {
        redirectToLogin();
        return null;
    }

    if (!res.ok) {
        window.location.href = '/';
        return null;
    }

    const { email, picture } = await res.json();
    const emailEl = document.getElementById('user-email');
    if (emailEl) emailEl.textContent = email;
    setUserAvatar(email, picture);
    document.getElementById('auth-bar')?.classList.remove('hidden');
    document.getElementById('app-content')?.classList.remove('hidden');
    return email;
}
