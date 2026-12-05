const apiBase = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080/api'

export type AuthUser = { id: string; email: string; roles: string[]; mustChangePassword: boolean }
export type AuthResponse = { accessToken: string; expiresIn: number; user: AuthUser }

let csrfRequest: Promise<void> | undefined
let refreshRequest: Promise<AuthResponse> | undefined
let sessionListener: ((result: AuthResponse | null) => void) | undefined

function csrfCookie() {
  const value = document.cookie.split('; ').find(cookie => cookie.startsWith('XSRF-TOKEN='))?.split('=').slice(1).join('=')
  return value ? decodeURIComponent(value) : ''
}

async function csrf() {
  if (csrfCookie()) return
  if (!csrfRequest) csrfRequest = fetch(`${apiBase}/v1/auth/csrf`, { credentials: 'include' }).then(async response => {
    if (!response.ok) throw new Error('Unable to initialize security verification.')
    await response.json()
    if (!csrfCookie()) throw new Error('Security verification cookie was not issued.')
  }).finally(() => { csrfRequest = undefined })
  return csrfRequest
}

export async function csrfHeaders() {
  await csrf()
  const token = csrfCookie()
  if (!token) throw new Error('Security verification cookie is unavailable.')
  return { 'X-XSRF-TOKEN': token }
}

export function subscribeSession(listener: (result: AuthResponse | null) => void) {
  sessionListener = listener
  return () => { if (sessionListener === listener) sessionListener = undefined }
}

async function request(path: string, init: RequestInit = {}) {
  const response = await fetch(`${apiBase}${path}`, { ...init, credentials: 'include', headers: { 'Content-Type': 'application/json', ...await csrfHeaders(), ...init.headers } })
  if (!response.ok) { const body = await response.json().catch(() => null); throw new Error(body?.message ?? 'Unable to complete the request.') }
  return response
}

export const authApi = {
  login: async (email: string, password: string) => (await request('/v1/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) })).json() as Promise<AuthResponse>,
  refresh: () => {
    if (!refreshRequest) refreshRequest = request('/v1/auth/refresh', { method: 'POST' }).then(response => response.json() as Promise<AuthResponse>).then(result => { sessionListener?.(result); return result }).catch(error => { sessionListener?.(null); throw error }).finally(() => { refreshRequest = undefined })
    return refreshRequest
  },
  logout: async () => { await request('/v1/auth/logout', { method: 'POST' }) },
  changePassword: async (token: string, newPassword: string) => { await request('/v1/auth/change-password', { method: 'POST', body: JSON.stringify({ newPassword }), headers: { Authorization: `Bearer ${token}` } }) },
}
