import { afterEach, expect, test, vi } from 'vitest'
import { adminApi } from './adminApi'

afterEach(() => { document.cookie = 'XSRF-TOKEN=; Max-Age=0; path=/'; vi.unstubAllGlobals() })

test('sends the shared CSRF token with every state-changing admin request', async () => {
  const fetchMock = vi.fn()
    .mockImplementationOnce(() => { document.cookie = 'XSRF-TOKEN=cookie-csrf; path=/'; return Promise.resolve(new Response(JSON.stringify({ token: 'masked-response-token' }), { status: 200 })) })
    .mockImplementation(() => Promise.resolve(new Response(JSON.stringify({}), { status: 200 })))
  vi.stubGlobal('fetch', fetchMock)

  await adminApi.createStaff('access', {})
  await adminApi.updateStaff('access', 'staff-1', {})
  await adminApi.createDepartment('access', {})
  await adminApi.updateDepartment('access', 'department-1', {})
  await adminApi.provision('access', 'staff-1', {})
  await adminApi.roles('access', 'staff-1', {})
  await adminApi.enabled('access', 'staff-1', false)
  await adminApi.resetPassword('access', 'staff-1', 'synthetic-password')

  expect(fetchMock).toHaveBeenCalledTimes(9)
  for (const [, options] of fetchMock.mock.calls.slice(1)) {
    expect((options as RequestInit).headers).toMatchObject({
      Authorization: 'Bearer access',
      'X-XSRF-TOKEN': 'cookie-csrf',
    })
  }
  expect(fetchMock.mock.calls[8][0]).toContain('/v1/admin/staff/staff-1/account/reset-password')
  expect(fetchMock.mock.calls[8][1]).toMatchObject({ method: 'POST', body: JSON.stringify({ newPassword: 'synthetic-password' }) })
  expect(fetchMock.mock.calls[0][1]).toMatchObject({ credentials: 'include' })
})

test('refreshes an expired access token once and retries the failed admin request', async () => {
  document.cookie = 'XSRF-TOKEN=cookie-csrf; path=/'
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(new Response(JSON.stringify({ accessToken: 'fresh-access', expiresIn: 600, user: { id: 'admin', email: 'admin@synthetic.test', roles: ['ADMIN'] } }), { status: 200 }))
    .mockResolvedValueOnce(new Response(JSON.stringify([]), { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)

  await expect(adminApi.departments('expired-access')).resolves.toEqual([])
  expect(fetchMock).toHaveBeenCalledTimes(3)
  expect((fetchMock.mock.calls[0][1] as RequestInit).headers).toMatchObject({ Authorization: 'Bearer expired-access' })
  expect((fetchMock.mock.calls[2][1] as RequestInit).headers).toMatchObject({ Authorization: 'Bearer fresh-access' })
})

test('deduplicates concurrent expired-token recovery and retries each request once', async () => {
  document.cookie = 'XSRF-TOKEN=cookie-csrf; path=/'
  const refreshed = { accessToken: 'fresh-access', expiresIn: 600, user: { id: 'admin', email: 'admin@synthetic.test', roles: ['ADMIN'] } }
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(new Response(JSON.stringify(refreshed), { status: 200 }))
    .mockResolvedValueOnce(new Response(JSON.stringify([]), { status: 200 }))
    .mockResolvedValueOnce(new Response(JSON.stringify({ staffCount: 0, activeStaffCount: 0, departmentCount: 0, enabledAccountCount: 1 }), { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)

  await expect(Promise.all([adminApi.departments('expired-access'), adminApi.dashboard('expired-access')])).resolves.toEqual([[], { staffCount: 0, activeStaffCount: 0, departmentCount: 0, enabledAccountCount: 1 }])
  expect(fetchMock.mock.calls.filter(([url]) => String(url).endsWith('/v1/auth/refresh'))).toHaveLength(1)
  expect(fetchMock).toHaveBeenCalledTimes(5)
})

test('does not refresh again when the one allowed retry is also unauthorized', async () => {
  document.cookie = 'XSRF-TOKEN=cookie-csrf; path=/'
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(new Response(JSON.stringify({ accessToken: 'fresh-access', expiresIn: 600, user: { id: 'admin', email: 'admin@synthetic.test', roles: ['ADMIN'] } }), { status: 200 }))
    .mockResolvedValueOnce(new Response(JSON.stringify({ message: 'Authentication is required.' }), { status: 401 }))
  vi.stubGlobal('fetch', fetchMock)

  await expect(adminApi.departments('expired-access')).rejects.toThrow('Authentication is required.')
  expect(fetchMock.mock.calls.filter(([url]) => String(url).endsWith('/v1/auth/refresh'))).toHaveLength(1)
  expect(fetchMock).toHaveBeenCalledTimes(3)
})
