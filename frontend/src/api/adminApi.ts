import { authApi, csrfHeaders } from './authApi'

const base = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080/api'

export type Department = { id: string; code: string; name: string; active: boolean }
export type Account = { id: string; email: string; roles: string[]; enabled: boolean; mustChangePassword: boolean }
export type Staff = { id: string; staffId: string; firstName: string; lastName: string; email: string; phoneNumber: string; department: Department; designation: string; employmentStatus: string; joiningDate: string; account: Account | null }
export type Page<T> = { content: T[]; page: number; size: number; totalElements: number; totalPages: number }
export type Dashboard = { staffCount: number; activeStaffCount: number; departmentCount: number; enabledAccountCount: number }
export type AuditActor = { id: string; email: string }
export type AuditEvent = { id: string; eventType: string; outcome: string; details: string | null; createdAt: string; actor: AuditActor | null; target: AuditActor | null }
export type AuditFilters = { eventType?: string; outcome?: string; from?: string; to?: string }

async function call(path: string, token: string, init: RequestInit = {}, retry = true) {
  const headers = { 'Content-Type': 'application/json', Authorization: `Bearer ${token}`, ...init.headers }
  if (init.method && init.method !== 'GET') Object.assign(headers, await csrfHeaders())
  const response = await fetch(`${base}${path}`, { ...init, credentials: 'include', headers })
  if (response.status === 401 && retry) return call(path, (await authApi.refresh()).accessToken, init, false)
  if (!response.ok) throw new Error((await response.json().catch(() => null))?.message ?? 'Unable to complete the request.')
  return response.json()
}

export const adminApi = {
  dashboard: (token: string) => call('/v1/admin/dashboard', token) as Promise<Dashboard>,
  departments: (token: string) => call('/v1/admin/departments', token) as Promise<Department[]>,
  createDepartment: (token: string, body: unknown) => call('/v1/admin/departments', token, { method: 'POST', body: JSON.stringify(body) }),
  updateDepartment: (token: string, id: string, body: unknown) => call(`/v1/admin/departments/${id}`, token, { method: 'PUT', body: JSON.stringify(body) }),
  staff: (token: string, query: string) => call(`/v1/admin/staff?${query}`, token) as Promise<Page<Staff>>,
  createStaff: (token: string, body: unknown) => call('/v1/admin/staff', token, { method: 'POST', body: JSON.stringify(body) }),
  updateStaff: (token: string, id: string, body: unknown) => call(`/v1/admin/staff/${id}`, token, { method: 'PUT', body: JSON.stringify(body) }),
  provision: (token: string, id: string, body: unknown) => call(`/v1/admin/staff/${id}/account`, token, { method: 'POST', body: JSON.stringify(body) }) as Promise<Account>,
  roles: (token: string, id: string, body: unknown) => call(`/v1/admin/staff/${id}/account/roles`, token, { method: 'PUT', body: JSON.stringify(body) }) as Promise<Account>,
  enabled: (token: string, id: string, enabled: boolean) => call(`/v1/admin/staff/${id}/account/enabled`, token, { method: 'PATCH', body: JSON.stringify({ enabled }) }) as Promise<Account>,
  resetPassword: (token: string, id: string, newPassword: string) => call(`/v1/admin/staff/${id}/account/reset-password`, token, { method: 'POST', body: JSON.stringify({ newPassword }) }) as Promise<Account>,
  audit: (token: string, page = 0, size = 20, filters: AuditFilters = {}) => { const query = new URLSearchParams({ page: String(page), size: String(size) }); for (const [key, value] of Object.entries(filters)) if (value) query.set(key, value); return call(`/v1/admin/audit-events?${query}`, token) as Promise<Page<AuditEvent>> },
}
