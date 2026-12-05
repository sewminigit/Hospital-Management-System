import { afterEach, expect, test, vi } from 'vitest'
import { authApi, subscribeSession } from './authApi'

afterEach(() => { document.cookie = 'XSRF-TOKEN=; Max-Age=0; path=/'; vi.unstubAllGlobals() })

test('deduplicates simultaneous refresh requests so one browser session does not trigger token reuse revocation', async () => {
  let resolveRefresh: (response: Response) => void = () => undefined
  const pendingRefresh = new Promise<Response>(resolve => { resolveRefresh = resolve })
  const fetchMock = vi.fn()
    .mockImplementationOnce(() => { document.cookie = 'XSRF-TOKEN=cookie-csrf; path=/'; return Promise.resolve(new Response(JSON.stringify({ token: 'masked-response-token' }), { status: 200 })) })
    .mockReturnValueOnce(pendingRefresh)
  vi.stubGlobal('fetch', fetchMock)
  const first = authApi.refresh()
  const second = authApi.refresh()
  expect(first).toBe(second)
  resolveRefresh(new Response(JSON.stringify({ accessToken: 'test-access-token', expiresIn: 60, user: { id: 'synthetic-id', email: 'synthetic@test.invalid', roles: ['ADMIN'] } }), { status: 200 }))
  await expect(first).resolves.toMatchObject({ user: { roles: ['ADMIN'] } })
  expect(fetchMock).toHaveBeenCalledTimes(2)
  expect(fetchMock.mock.calls[1][1]).toMatchObject({ headers: expect.objectContaining({ 'X-XSRF-TOKEN': 'cookie-csrf' }), credentials: 'include' })
})

test('notifies the session owner when refresh fails so protected state is cleared', async () => {
  document.cookie = 'XSRF-TOKEN=cookie-csrf; path=/'
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ message: 'Authentication is required.' }), { status: 401 }))
  vi.stubGlobal('fetch', fetchMock)
  let update: unknown = 'unchanged'
  const unsubscribe = subscribeSession(result => { update = result })

  await expect(authApi.refresh()).rejects.toThrow('Authentication is required.')
  expect(update).toBeNull()
  unsubscribe()
})
