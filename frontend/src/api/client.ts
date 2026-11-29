export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

let onSessionExpired: () => void = () => {};
export const setSessionExpiredHandler = (handler: () => void) => { onSessionExpired = handler; };

const FALLBACK: Record<number, string> = {
  400: 'The request was not accepted. Check the fields and try again.',
  401: 'Your session has ended. Sign in again.',
  403: 'Your role does not allow this action.',
  404: 'That record was not found in this workspace.',
  409: 'This conflicts with an existing record.',
  502: 'Stripe could not be reached. Try again in a moment.',
  503: 'Email is not configured on the server.',
};

async function send(path: string, init: RequestInit) {
  try {
    return await fetch(path, { credentials: 'same-origin', ...init });
  } catch {
    throw new ApiError(0, 'The server cannot be reached. Check your connection and try again.');
  }
}

// One refresh at a time: the backend rotates the refresh token on every use.
let refreshing: Promise<boolean> | null = null;
export function refreshSession() {
  refreshing ??= send('/api/auth/refresh', { method: 'POST' })
    .then(response => response.ok)
    .finally(() => { refreshing = null; });
  return refreshing;
}

async function attempt(method: string, path: string, body: unknown) {
  const headers: Record<string, string> = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (method !== 'GET') {
    const csrf = await send('/api/auth/csrf', {});
    if (!csrf.ok) throw new ApiError(csrf.status, 'Could not verify the request. Reload the page.');
    const { headerName, token } = await csrf.json();
    headers[headerName] = token;
  }
  return send(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
}

export async function request<T>(method: string, path: string, body?: unknown, { auth = true } = {}): Promise<T> {
  let response = await attempt(method, path, body);
  if (response.status === 401 && auth) {
    await refreshSession();
    // Retry even if the refresh failed: another tab may have just renewed the cookies.
    response = await attempt(method, path, body);
    if (response.status === 401) onSessionExpired();
  }
  if (!response.ok) {
    let message = FALLBACK[response.status] ?? `Something went wrong (error ${response.status}).`;
    if (!(response.status === 401 && auth)) {
      const data = await response.json().catch(() => null);
      if (typeof data?.message === 'string' && data.message) message = data.message;
    }
    throw new ApiError(response.status, message);
  }
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
