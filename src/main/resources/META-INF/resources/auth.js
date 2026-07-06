/**
 * Checks authentication state and updates the auth bar.
 * If not authenticated or forbidden, redirects to '/' (index.html handles login).
 * Returns the authenticated email on success, or null if redirecting.
 */
export async function checkAuth() {
    const res = await fetch('/api/auth/me', { redirect: 'manual' });

    if (res.type === 'opaqueredirect' || res.status === 401 || res.status === 403) {
        window.location.href = '/';
        return null;
    }

    if (!res.ok) {
        window.location.href = '/';
        return null;
    }

    const { email } = await res.json();
    const emailEl = document.getElementById('user-email');
    if (emailEl) emailEl.textContent = email;
    document.getElementById('auth-bar')?.classList.remove('hidden');
    document.getElementById('app-content')?.classList.remove('hidden');
    return email;
}
