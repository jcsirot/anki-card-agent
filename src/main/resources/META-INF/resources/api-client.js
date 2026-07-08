const SESSION_EXPIRED_REASON = 'session-expired';

let redirectInProgress = false;

export function isAuthExpiredResponse(response) {
    return response.type === 'opaqueredirect' || response.status === 401 || response.status === 403;
}

export function redirectToLogin(reason = SESSION_EXPIRED_REASON) {
    if (redirectInProgress) {
        return;
    }
    redirectInProgress = true;

    const loginUrl = new URL('/', window.location.origin);
    if (reason) {
        loginUrl.searchParams.set('reason', reason);
    }
    window.location.assign(loginUrl.toString());
}

export async function apiFetch(input, init = {}) {
    const response = await fetch(input, { ...init, redirect: 'manual' });
    if (isAuthExpiredResponse(response)) {
        redirectToLogin();
        throw new Error('Session expirée.');
    }
    return response;
}
